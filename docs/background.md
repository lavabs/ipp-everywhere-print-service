# Background: why saved printers disappear off Wi-Fi

Date of investigation: 2026-12-02. Device: Pixel 10 Pro, GrapheneOS, Android 17 (SDK 37).
Built-in service: package `com.android.bips`, versionName 17.

## Symptom

A CUPS queue was added in Android's Default Print Service with *Add printer by IP address* as
`ipps://print.example.com:443/printers/Samsung-M2022W`, with the phone on cellular plus a
Tailscale VPN (Wi-Fi off). The dialog closed with no error, but the printer never showed in the
print dialog ("All printers…") or in the service's own settings, which stayed on
"Searching for printers".

## What was ruled out

- **Network/DNS/TLS**: the phone reached the server through the tailnet. The Gateway log showed
  `POST /printers/Samsung-M2022W` from the phone's tailnet address, HTTP 200.
- **The printer is supported**: CUPS answered `Get-Printer-Attributes` with `successful-ok`
  (3114 bytes) listing `application/pdf`, `image/pwg-raster`, `application/pclm`, IPP 2.1 and
  a `printer-uuid`. The service's `isSupported` rule is
  `canPrintPCLm || canPrintPDF || canPrintPWG`, which is satisfied.
- **The add succeeded**: the service's Add printer screen lists the printer under
  *Saved printers* ("Samsung-M2022W @ print", host `print.example.com`).

## Root cause

`ManualDiscovery.onStart()` only reports saved printers when `WifiMonitor` says a network is
"connected", and `WifiMonitor` registers its `NetworkCallback` for **only**
`TRANSPORT_WIFI` and `TRANSPORT_ETHERNET`. On cellular + VPN no such network exists, so
`allPrintersLost()` runs and the saved printer is never published to the discovery session.

Relevant upstream code (AOSP `platform/packages/services/BuiltInPrintService`):

```java
// src/com/android/bips/util/WifiMonitor.java
NetworkRequest.Builder builder = new NetworkRequest.Builder();
builder.addTransportType(NetworkCapabilities.TRANSPORT_WIFI);
builder.addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET);
mConnectivityManager.registerNetworkCallback(builder.build(), mNetworkCallback);
```

```java
// src/com/android/bips/discovery/ManualDiscovery.java
void onStart() {
    mWifiMonitor = WifiMonitor.getInstance(getPrintService(), mListener = isConnected -> {
        if (isConnected) {
            for (DiscoveredPrinter printer : getSavedPrinters()) {
                mCapabilitiesCache.request(printer, false, capabilities -> {
                    if (capabilities != null) printerFound(printer);
                });
            }
        } else {
            allPrintersLost();
        }
    });
}
```

`WifiMonitor` has three users: `WifiMonitor.java`, `ManualDiscovery.java` and
`ipp/CapabilitiesCache.java`; all three need review (the cache evicts on connectivity change).
`CapabilitiesCache` also uses a **500 ms first-pass timeout** (`FIRST_PASS_TIMEOUT`), which is
tight for cellular + VPN round trips; the second pass is 8 s.

## Other facts worth knowing

- The service's manual-add dialog accepts `ipp://` or `ipps://`, an optional port and path.
  With no scheme it tries `ipp://host:631/ipp/print`, `ipp://host:80/ipp/print`, `ipps://host:631`,
  `ipps://host:443`, `ipps://host:10443` and a few path variants, and saves the first that
  answers (`ManualDiscovery.IPP_URIS`).
- A bare `ipps://host` means **port 631**, not 443.
- On success the dialog closes silently; on failure it shows "No printer found" or
  "printer not supported".
- Release builds log nothing from the service, and `libwprint` native logging is compiled out, so
  on-device diagnosis needs server-side logs (CUPS `AccessLogLevel all`).
- TLS for `ipps://` uses libcups (`httpConnect2` with `HTTP_ENCRYPTION_ALWAYS` for ipps) plus a
  server-certificate callback (`ipp_server_cert_cb` in `jni/ipphelper/ipphelper.c`) and a Java
  `CertificateStore` keyed by printer UUID.

## Reference setup used during the investigation (anonymized)

CUPS with a driverless queue, reachable over a tailnet:

- `ipps://print.example.com:443/printers/Samsung-M2022W`: Let's Encrypt certificate via an
  Envoy gateway, allowlisted to the tailnet and the home LAN.
- `ipps://100.64.0.10:631/printers/Samsung-M2022W`: CUPS's own self-signed certificate
  (trust-on-first-use test case).

The real hostnames and addresses are Adam's private infrastructure and are deliberately replaced
with placeholders here because this file is published. Ask Adam for the live values when doing
manual on-device verification, and never commit them into tests or fixtures.
