## LWS+ Changelog

#### v1.0.0
* Fork of lWS v07.00.00 (last release 2018, project abandoned)
* HTTPS support with auto-generated self-signed certificate (RSA 2048, TLS 1.2/1.3)
* HTTPS enabled by default
* Target SDK updated to API 36 (Android 16)
* Minimum SDK raised to API 21 (Android 5.0)
* Migrated from android.preference.* to androidx.preference
* ConnectivityManager NetworkCallback replaces deprecated CONNECTIVITY_ACTION broadcast
* stopForeground(STOP_FOREGROUND_REMOVE) replaces deprecated boolean overload
* WifiInfo.getIpAddress() replaced with LinkProperties on API 29+
* PendingIntent FLAG_IMMUTABLE added (required on API 31+)
* android:exported declared on all manifest components (required on API 31+)
* FOREGROUND_SERVICE_DATA_SYNC permission added (required on API 34+)
* data_extraction_rules.xml and backup_rules.xml added (required on API 31+)
* Directory traversal check moved after URL decode (security fix)
* Null check on readLine() to prevent NPE on abrupt disconnection
* HTTP request parsing hardened with startsWith() instead of substring()
* MIME type keys fixed for .c .cpp .sh .py extensions (were never matched)
* clientList periodic pruning to prevent memory leak
* OI File Manager replaced with CX File Explorer + ACTION_OPEN_DOCUMENT_TREE
* AGP 8.7, Gradle 8.9, Java 17, mavenCentral() replaces defunct jcenter()
* Project renamed to LWS+

---

## lWS Original Changelog (archived)

#### v07.00.00 (g)
* Support Android O/P
* Fallback bind to loopback
* Several fixes

#### v06.03.00b (g1b3161b)
* Fix get AP IP address
* Fix screen state after switcing off service from notification

#### v06.02.00b (g521f4fb)
* Request permission if need
* FOREGROUND_SERVICE permission if need
* Fix UTF-8 encoded document root

#### v06.01.00b (g728324c)
* Fix notification for Android 9 (P) (API 28)
* Bind to loopback as fallback
* minSdk is 10

#### v06.00.00f (gbf50d54)
#### v05.01.02f (g64632fd)
#### v05.01.01f (g9538229)
* Fake versions to trigger F-Droid publish

#### v05.01.00b (g462fd90)
* Update gradle configuration for Android Studio 3.2

#### v05.00.00 (g2145b67)
* Change lWS.QR call according to new API
