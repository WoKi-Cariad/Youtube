# YoutubeWrapper (PoC)

Schlanke YouTube-Wrapper-App für Android Automotive (läuft zum Entwickeln auch auf Phone-/Tablet-Emulatoren).
Ziel des PoC: zeigen, dass eine eigene App auf Basis der **System-WebView** deutlich schneller und robuster ist als die bisherige Store-App (ACCESS Twine4Car, eigenes Chromium 120, 146 MB APK).

| | Alte App (1753) | Dieser PoC |
|---|---|---|
| Engine | eigenes Chromium 120 | System-WebView (aktualisiert sich mit dem System) |
| APK (Release) | 146 MB | ca. 1,3 MB |
| Eigene Berechtigungen | 12, u. a. Kamera, Mikrofon, Speicher | INTERNET, ACCESS_NETWORK_STATE |
| YouTube-Anpassungen | 3 MutationObserver auf das ganze Dokument | reines CSS + Media-Events, kein Observer |
| Audio-Fokus | Polling im Sekundentakt | Android-Callbacks (in der System-WebView eingebaut) |
| Start | blockierender Lizenz-Call im `onCreate` | nichts Blockierendes auf dem Main-Thread |

## Bauen und starten

Voraussetzungen: aktuelles Android Studio, JDK 17+ (bringt Android Studio mit), Android SDK Platform 37.

1. Repo in Android Studio öffnen (`File > Open`), Gradle-Sync abwarten.
2. Emulator anlegen, am besten ein **Automotive-Image** (Device Manager > Automotive), sonst ein normales Phone/Tablet-Image.
3. Run `app`.

Kommandozeile: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

Versionen (Stand 22.12.2026): AGP 9.5.3, Gradle 9.9.4, compileSdk 37, targetSdk 36, minSdk 29. Falls dein Android Studio AGP 9.5 noch nicht unterstützt, in `gradle/libs.versions.toml` `agp` auf die von Android Studio vorgeschlagene Version setzen.

## Was drin ist

| Nr. | Funktion | Wo |
|---|---|---|
| F1 | m.youtube.com im Vollbild, Dark Theme | `MainActivity`, `themes.xml` |
| F3 | Qualität auf 720p begrenzt | `assets/inject/youtube.js` (`Config.MAX_QUALITY`) |
| F4 | Audio-Fokus: Pause bei Verlust, Fortsetzen nach Navi-Ansage/Telefon, Ducking | eingebaut in der System-WebView (Chromium `AudioFocusDelegate`) |
| F5 | MediaSession: Play/Pause/Next/Previous/Seek für Lenkradtasten | `MediaSessionController`, `PageBridge` |
| F6 | Fahrbeschränkung: Video wird abgedeckt, Ton läuft weiter | `DrivingRestrictionController` |
| F7 | Ausgeblendet: Anmelden, Sprachsuche, "App öffnen", Teilen | `assets/inject/youtube.css` |
| F9 | Letzte Seite wird 12 h lang wiederhergestellt | `SessionStore` |
| F10 | Offline-Hinweis, automatischer Reload, Fehlerseite mit "Erneut versuchen" | `ConnectivityController`, `MainActivity` |
| F12 | Zurück: erst Vollbild verlassen, dann YouTube-Zurück, dann App schließen | `MainActivity.backCallback` |
| F14 | Auto-Unmute beim Autoplay | `youtube.js` |
| – | Ton läuft im Hintergrund weiter (Page Visibility bleibt "visible") | `youtube.js` |
| – | Renderer-Absturz: WebView wird neu aufgebaut statt App-Crash | `onRenderProcessGone` |
| – | Nur YouTube-/Google-Login-Hosts erlaubt, `intent:`/`vnd.youtube:` blockiert | `Config.ALLOWED_HOST_SUFFIXES` |

Bewusst noch **nicht** drin: A/V-Sync-Einstellung (F8, braucht eine Engine-API, die die System-WebView nicht hat), Auto-Vollbild nach 10 s (F11), lokale Datenschutzerklärung (F13), Lizenzaktivierung bei ACCESS/Harman, Eintrag in der Media-Quellenliste des Fahrzeugs (braucht einen `MediaBrowserService`).

Annahmen bis zur Klärung: Fahrbeschränkung = Video abdecken, Ton weiter; A/V-Sync entfällt; keine Lizenzaktivierung; Auto-Unmute bleibt.

Mehr: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · Testanleitung: [docs/TESTING.md](docs/TESTING.md)
