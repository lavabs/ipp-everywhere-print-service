#!/usr/bin/env bash
# Builds the host TLS test and runs it against local `openssl s_server` instances.
# Needs: cmake, make, perl, a C compiler, the openssl CLI. No network except the pinned source
# downloads, and no private data: it generates a throwaway certificate for "localhost".
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
build="${WPRINT_TEST_BUILD:-$here/../../build/native-tests}"
mkdir -p "$build"
cmake -S "$here" -B "$build" -DCMAKE_BUILD_TYPE=Release >/dev/null
cmake --build "$build" --target tls_policy_test -j"$(nproc)" >/dev/null
test_bin="$build/tls_policy_test"

work="$(mktemp -d)"
server_pid=""
cleanup() { [ -n "$server_pid" ] && kill "$server_pid" 2>/dev/null || true; rm -rf "$work"; }
trap cleanup EXIT

openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 2 \
  -subj "/CN=localhost" -addext "subjectAltName=DNS:localhost" \
  -keyout "$work/key.pem" -out "$work/cert.pem" 2>/dev/null

failures=0
passes=0
skips=0

start_server() { # port, extra s_server args...
  local port=$1; shift
  openssl s_server -accept "$port" -cert "$work/cert.pem" -key "$work/key.pem" -www -quiet \
    "$@" >"$work/server.log" 2>&1 &
  server_pid=$!
  for _ in $(seq 1 50); do
    if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then return 0; fi
    kill -0 "$server_pid" 2>/dev/null || return 1
    sleep 0.1
  done
  return 1
}

stop_server() { kill "$server_pid" 2>/dev/null || true; wait "$server_pid" 2>/dev/null || true; server_pid=""; }

# name, expected substring(s) separated by '|', port, mode, s_server args...
check() {
  local name=$1 expect=$2 port=$3 mode=$4; shift 4
  if ! start_server "$port" "$@"; then
    echo "SKIP  $name (server could not start with: $*)"; skips=$((skips+1)); return
  fi
  local out; out="$("$test_bin" localhost "$port" "$mode" 2>/dev/null || true)"
  stop_server
  local ok=1 e
  IFS='|' read -ra want <<<"$expect"
  for e in "${want[@]}"; do [[ "$out" == *"$e"* ]] || ok=0; done
  if [ $ok = 1 ]; then echo "PASS  $name   [$out]"; passes=$((passes+1))
  else echo "FAIL  $name   expected '$expect' got [$out]"; failures=$((failures+1)); fi
}

p=47100
check "TLS1.2+1.3 server, validator accepts"      "connected=1|calls=1|pem=1|host_ok=1" $((p+1)) accept
check "validator rejects the chain"                "connected=0|calls=1"                $((p+2)) reject
check "no validator installed fails closed"        "connected=0|calls=0"                $((p+3)) none
check "TLS 1.2 only server"                        "connected=1|calls=1"                $((p+4)) accept -tls1_2
check "TLS 1.3 only server"                        "connected=1|calls=1"                $((p+5)) accept -tls1_3
check "TLS 1.1 only server is refused"             "connected=0|calls=0"                $((p+6)) accept -tls1_1 -cipher 'ALL:@SECLEVEL=0'
check "TLS 1.0 only server is refused"             "connected=0|calls=0"                $((p+7)) accept -tls1 -cipher 'ALL:@SECLEVEL=0'

# A server that is not TLS at all
python3 - "$((p+8))" <<'PY' &
import socket, sys
s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
s.bind(("127.0.0.1", int(sys.argv[1]))); s.listen(5)
s.settimeout(8)
try:
    while True:
        c, _ = s.accept(); c.sendall(b"HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n"); c.close()
except Exception:
    pass
PY
plain_pid=$!
sleep 0.5
out="$("$test_bin" localhost "$((p+8))" accept 2>/dev/null || true)"
kill "$plain_pid" 2>/dev/null || true
if [[ "$out" == *"connected=0|"* || "$out" == *"connected=0 "* ]]; then echo "PASS  plain-HTTP server is refused   [$out]"; passes=$((passes+1))
else echo "FAIL  plain-HTTP server is refused   got [$out]"; failures=$((failures+1)); fi

echo "passed=$passes failed=$failures skipped=$skips"
[ "$failures" = 0 ]
