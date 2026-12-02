/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.bips.ipp

import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Test-only certificates generated with keytool for the example names used in the tests (see
 * docs/test-plan.md). They contain no real hostnames. Validity is 100 years except EXPIRED.
 */
object TestCertificates {
    /** Private CA that signed [LEAF]. */
    const val CA = """-----BEGIN CERTIFICATE-----
MIIDDjCCAfagAwIBAgIIKhCcfaQNDQIwDQYJKoZIhvcNAQELBQAwJDEQMA4GA1UE
ChMHRXhhbXBsZTEQMA4GA1UEAxMHVGVzdCBDQTAgFw0yNjEyMDIxNDM0MzZaGA8y
MTI2MTEwODE0MzQzNlowJDEQMA4GA1UEChMHRXhhbXBsZTEQMA4GA1UEAxMHVGVz
dCBDQTCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAKkGEzn7fd02k4iB
uvB3kOBGPJnXA+s2X7bHlzxS320+IAmR2dPpw6/UNKfp77vh8qSoswpTIJLQNCxO
YaFsSwLiLC/4zpJKxsE4avXqlAoJpkovuu18D0mbQWyEJY2I7EF/K3trR0XCxQAW
SLLPLs3OHzPH2W8sz4EoWU7FUP5fBfO4uetuZWgZ+wqzitw2Qaon/U+2bmOIa4jp
9BQ9EJHpVwjpnbWTXeoeONQyRhmwgCxuilPQGmuPf9jH467IEaNvDuPaNuxwlLPL
BO7drgy9UtcdCrrxoG8e9fHAI+QBoBb3coFRK1fTvmrhtZho6RK4Kyj+1mWCBjCE
rzfI2UECAwEAAaNCMEAwHQYDVR0OBBYEFO8SsVKljnQVq5Js71l3oMsA6B3yMA4G
A1UdDwEB/wQEAwIBBjAPBgNVHRMBAf8EBTADAQH/MA0GCSqGSIb3DQEBCwUAA4IB
AQCTNT1xmGO0N/lqSnbFUIWn0esTnNot9dPJzMwFBcQdY6Ul8W06P2F3uKp+QSbD
RVL1CbAYW9FrUcs9pUK2NQbRCHGvu+pHjmqDWcBKh0Ju6vMLFfMZuE9I49/tBEcd
NDCSR0Al1dYIBSwTQiaJjpx84WMdpiElYarjUJ6ttRuVB22THnwrSF2lF1KHRM0d
wQ0DIGpdkD8CgemrmE7t/NrBOf+tTyx+0+okh1wNoUEIm+x/VQ7kqB+096bakiUE
n/O18yGiXMiGtRTvQkQ3Sz+Hd39+c7uhaa20eK0m/bY/e+VmgdGVkioc5kXCfZhz
apRNGMT7Hyt4Ql9+V8N5HNuO
-----END CERTIFICATE-----"""
    /** CA-signed. SAN: print.example.com, *.tail.example.net, 100.64.0.1 */
    const val LEAF = """-----BEGIN CERTIFICATE-----
MIIDYjCCAkqgAwIBAgIIBRNVS8OD84cwDQYJKoZIhvcNAQEMBQAwJDEQMA4GA1UE
ChMHRXhhbXBsZTEQMA4GA1UEAxMHVGVzdCBDQTAgFw0yNjEyMDIxNDM0MzZaGA8y
MTI2MTEwODE0MzQzNlowHDEaMBgGA1UEAxMRcHJpbnQuZXhhbXBsZS5jb20wggEi
MA0GCSqGSIb3DQEBAQUAA4IBDwAwggEKAoIBAQCyle5x+O5zJiMTSrGS3ynHycks
H4Wnou8eOrsqEiWckqLxTXrd2BMFMaftd0GFLrHQKti1VEhcYVgX2N1OHGi8e4Ye
fP7OD4Gbs8jpZAU1CGbedrc8mGYVBotmZaGnG7kbxuzkSAMBmJZiM+zAHX0xvtRh
vKv2qFyXUzSU+TV2QMk06JYb3ZH3N6OmFAGm+YLI+FeYrhkB5tSYZC8igdvAjRg6
/L46w2feMttJBnXvrhSMsjUO+Y7V5rqbwdV4Zi6VPpo7Tb0SG0CaO90LZQhLcXil
DjWWiiPseEV7sFHFnpkCCTwxAazO6FG4vkNTeHfHLxjPTdIElLFduxpXi5kFAgMB
AAGjgZ0wgZowHQYDVR0OBBYEFKEaX5CLAUNHfCVWgqilv8XF0XjOMAsGA1UdDwQE
AwIFoDA2BgNVHREELzAtghFwcmludC5leGFtcGxlLmNvbYISKi50YWlsLmV4YW1w
bGUubmV0hwRkQAABMB8GA1UdIwQYMBaAFO8SsVKljnQVq5Js71l3oMsA6B3yMBMG
A1UdJQQMMAoGCCsGAQUFBwMBMA0GCSqGSIb3DQEBDAUAA4IBAQB12f/xXuTsqzi/
fXRZdOP8QYoICbht2UO1jQJKLzJGoVjoeUQe/5AGp7wptzjmfM/SkqEai5bb1VHa
bb5P59aZrhGaX3XlQ2FerwMAUy0E96nq++cgyJVFVxQ1clZvKvHDkpA9gMy6CqFn
iD9Yqog3Q53hobN/ZsZWmbMhYGATH/I4yPqH6ZEM42e2AKR4VvayvSMDjm7Dg+ku
zn+bxZQQl9ieO5GZbizaWW+/EMk2UDMthp0gRGk5ilzy0u/GiUzmpMkldshaIWGc
mNqPJgKVfjiOc7IKqTZ2nuG6gpIVzcSZkMCchqc9A0oMxoUVYGmr1jkLES5unl1D
c7XAYI1j
-----END CERTIFICATE-----"""
    /** Self-signed EC. SAN: printer.example.org */
    const val SELF_SIGNED = """-----BEGIN CERTIFICATE-----
MIIBdTCCARugAwIBAgIIaqIbYh96xtUwCgYIKoZIzj0EAwIwHjEcMBoGA1UEAxMT
cHJpbnRlci5leGFtcGxlLm9yZzAgFw0yNjEyMDIxNDM0MzdaGA8yMTI2MTEwODE0
MzQzN1owHjEcMBoGA1UEAxMTcHJpbnRlci5leGFtcGxlLm9yZzBZMBMGByqGSM49
AgEGCCqGSM49AwEHA0IABLJbcUhn4ZxATH6SuZvngdjcuFRu8yt/r1x6ge97OYOS
mEGHjBrC3V51ENQ+aV122fq2ZusUlwNdqA2PZEf28aWjQTA/MB0GA1UdDgQWBBSj
thDQ4rp2uv7XcCX+ExnMZlq4XzAeBgNVHREEFzAVghNwcmludGVyLmV4YW1wbGUu
b3JnMAoGCCqGSM49BAMCA0gAMEUCIQD+USvEJuv0TAhDFIZNUvmwg3/YUIWiD/Q1
uRKJTnbZTAIgckCfcAfZRuKFaPyltzuqlky7Erv09lz/di2fNJNgCJM=
-----END CERTIFICATE-----"""
    /** Another key for the same name, as after a key rotation. */
    const val SELF_SIGNED_ROTATED = """-----BEGIN CERTIFICATE-----
MIIBdTCCARugAwIBAgIIO/utkjR7MVcwCgYIKoZIzj0EAwIwHjEcMBoGA1UEAxMT
cHJpbnRlci5leGFtcGxlLm9yZzAgFw0yNjEyMDIxNDM0MzdaGA8yMTI2MTEwODE0
MzQzN1owHjEcMBoGA1UEAxMTcHJpbnRlci5leGFtcGxlLm9yZzBZMBMGByqGSM49
AgEGCCqGSM49AwEHA0IABKB/wideAmMr6b/e6o49s8K6LjfliyRmsMig3PX9H4iK
yNHud9SuIcGzNgA5aGXonXrloTA2+9h5qZiBFl0DPPijQTA/MB0GA1UdDgQWBBRU
wIIrYNNjp+a0i3dJL/6bLZIM9TAeBgNVHREEFzAVghNwcmludGVyLmV4YW1wbGUu
b3JnMAoGCCqGSM49BAMCA0gAMEUCIQCZwkYEkoMWB+qjMdyIo5mZf2+hyYUQpXd0
Zz/KdoQV8wIgK3UrNOGB/jYox14iSz9Vg6UTz04crrTQT9tYK1zOxwk=
-----END CERTIFICATE-----"""
    /** Self-signed, CN=print.example.com and no subject alternative name at all. */
    const val NO_SAN = """-----BEGIN CERTIFICATE-----
MIIBUDCB96ADAgECAghJwIrKhixmgzAKBggqhkjOPQQDAjAcMRowGAYDVQQDExFw
cmludC5leGFtcGxlLmNvbTAgFw0yNjEyMDIxNDM0MzhaGA8yMTI2MTEwODE0MzQz
OFowHDEaMBgGA1UEAxMRcHJpbnQuZXhhbXBsZS5jb20wWTATBgcqhkjOPQIBBggq
hkjOPQMBBwNCAARzHOOFiCDZYFU2Yoxb5HVtxHtyaxI6tF8qRTH5vxVXWOeYE4qy
90TXXpwiyU4UN5wP8UCgqDf0hLJunNwenIqhoyEwHzAdBgNVHQ4EFgQUvLSEIga0
Kcx63/t9bklW1Ww+xxAwCgYIKoZIzj0EAwIDSAAwRQIhAOnVfzw5KrWjU6k3RLH/
2//Ko9sa6F2rHtw4mUPr4lBzAiBpFoZac0c0zf/rp6ijjO8BH6JIW0npd1k50sV2
eSAGIA==
-----END CERTIFICATE-----"""
    /** Self-signed, SAN old.example.org, expired in 2020. */
    const val EXPIRED = """-----BEGIN CERTIFICATE-----
MIIBaTCCAQ6gAwIBAgIJAJBFRotkXBO0MAoGCCqGSM49BAMCMBoxGDAWBgNVBAMT
D29sZC5leGFtcGxlLm9yZzAeFw0xOTEyMzEyMzAwMDBaFw0yMDAxMzAyMzAwMDBa
MBoxGDAWBgNVBAMTD29sZC5leGFtcGxlLm9yZzBZMBMGByqGSM49AgEGCCqGSM49
AwEHA0IABDLKgOJxCEkd8mzhUnKBQkev0Gu1w8AR9NlIt/YXPJEd2uLZWfdP7ugi
vpYdJZLBIF3D8PYZsoJXEhqgvDaXZiajPTA7MB0GA1UdDgQWBBR+ctosZVq9FN/V
VnHqeY75XHS7GjAaBgNVHREEEzARgg9vbGQuZXhhbXBsZS5vcmcwCgYIKoZIzj0E
AwIDSQAwRgIhAJavXOrzgbZZjnl67kzaMC0/y7mTpGHfcvVwdyud2nIXAiEAp4O1
DMgbJTF4b3JOpenDoRuLwakmiPoKOUgv0gU8BOU=
-----END CERTIFICATE-----"""
    /** Self-signed, SAN ip 100.64.0.10 and fd7a:115c:a1e0::2. */
    const val IP_ONLY = """-----BEGIN CERTIFICATE-----
MIIBVjCB/aADAgECAgkAq4crd/EB9hAwCgYIKoZIzj0EAwIwDTELMAkGA1UEAxMC
aXAwIBcNMjYxMjAyMTQzNDM5WhgPMjEyNjExMDgxNDM0MzlaMA0xCzAJBgNVBAMT
AmlwMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE0umymP8Zyj4Yy3ge3F+F2piE
kcy7NVOOBHT6g7JVJRa47+nKTA2KTAG+JAp9Cd4i3+fCWeXBoKVsOw0nE2QyX6NE
MEIwHQYDVR0OBBYEFKkGck2QRBMwlzPFrQ9dLRFAtQ3tMCEGA1UdEQQaMBiHBGRA
AAqHEP16EVyh4AAAAAAAAAAAAAIwCgYIKoZIzj0EAwIDSAAwRQIhANTcZn/eeAYQ
7Z9/0F6JVc2uXqaOuATqJaxWFnfx0z1+AiAxIxh7QynxTnzBXtfIf1vv83vvoRcO
7bBqAn939tQWkQ==
-----END CERTIFICATE-----"""

    fun parse(pem: String): X509Certificate = CertificateFactory.getInstance("X.509")
        .generateCertificate(ByteArrayInputStream(pem.toByteArray())) as X509Certificate

    fun der(pem: String): ByteArray = parse(pem).encoded
}
