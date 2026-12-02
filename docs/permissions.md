# Permissions and exported components

Checked against the release APK with `aapt2 dump permissions` and `aapt2 dump xmltree`.

## Permissions

| Permission | Why |
| --- | --- |
| `INTERNET` | Talk to the printer the user chose. Nothing else is contacted. |
| `ACCESS_NETWORK_STATE` | Know whether a local (Wi-Fi/Ethernet) or any internet-capable network is up, to decide which saved printers may be probed. |
| `CHANGE_WIFI_MULTICAST_STATE` | Hold a multicast lock while discovering printers with mDNS on Wi-Fi. |
| `WAKE_LOCK` | Acquiring the Wi-Fi lock that keeps Wi-Fi awake while a print job is sent requires it. |
| `ACCESS_LOCAL_NETWORK` (Android 17, runtime) | mDNS discovery and printing to printers on the local network. Requested after an explanation; optional. Printers reached over the internet or a VPN work without it. |
| `POST_NOTIFICATIONS` (runtime) | Show the "printer certificate needs your decision" notification. Requested after an explanation; optional. Without it a blocked job still shows the reason in the print UI, and trust can be given by re-adding the printer. |

Removed from upstream: `NEARBY_WIFI_DEVICES`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` (Wi-Fi Direct),
`READ_PRINT_SERVICES`, `READ_PRINT_SERVICE_RECOMMENDATIONS`,
`SUBSTITUTE_SHARE_TARGET_APP_NAME_AND_ICON`, `QUERY_ALL_PACKAGES` (all system-only or unused by a
normal app).

## Application flags

`allowBackup=false`, `fullBackupContent=false` and `dataExtractionRules` excluding everything (saved
printers and pinned keys must never leave the device), `usesCleartextTraffic=false`,
`memtagMode=sync`. Saved printers, pins and settings live in app-private storage only; the pins file
is in `filesDir`, not the cache.

## Components

| Component | Exported | Reason |
| --- | --- | --- |
| `BuiltInPrintService` | yes | The print service; protected by `BIND_PRINT_SERVICE`, which only the system holds. |
| `MoreOptionsActivity`, `AddPrintersActivity` | yes | The print service's configuration screens; protected by `START_PRINT_SERVICE_CONFIG_ACTIVITY`, which only the system holds. |
| `ImagePrintActivity`, `PdfPrintActivity` | yes | **Kept exported by decision**: they put "Print" in the share sheet for images and PDFs. They are the only exported components any app can start. They accept only `content://` URIs (so `file://` and `android.resource://` cannot be used to make them read this app's private files). Remove them from the manifest to drop the convenience and the surface. |
| `CertificateTrustActivity` | no | Opened only from the app's own notification. |
| `PdfRenderService` | no, isolated process | Renders PDFs with the platform `PdfRenderer` away from the main process. |
| `androidx.startup.InitializationProvider` | no | Pulled in by AndroidX. |

Removed: `androidx.profileinstaller.ProfileInstallReceiver` (exported by the library; not needed).
