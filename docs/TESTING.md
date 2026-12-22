# Testanleitung (Emulator)

Ergebnisse bitte als Liste zurückgeben: Test-ID, OK/NOK, bei NOK kurz was passiert ist, dazu `adb logcat`-Auszug.
Logcat nur für diese App: `adb logcat --pid=$(adb shell pidof de.woki92.ytwrapper)`

```bash
PKG=de.woki92.ytwrapper
adb shell dumpsys package com.google.android.webview | grep versionName   # WebView-Version notieren
```

## A. Grundfunktion

| ID | Schritt | Erwartung |
|---|---|---|
| A1 | App starten | Splash, dann m.youtube.com im Dark Theme, kein weißer Blitz |
| A2 | Video antippen | Video startet mit Ton (nicht stumm) |
| A3 | Vollbild-Button im Player | Vollbild, Systemleisten weg |
| A4 | Zurück im Vollbild | Vollbild endet, Video läuft weiter |
| A5 | Zurück auf Startseite | App schließt |
| A6 | App schließen, neu starten (< 12 h) | gleiche Seite wie zuletzt |
| A7 | Anmelde-Button, Mikrofon-Symbol, Teilen-Buttons, "App öffnen" im Menü | nicht sichtbar |
| A8 | Systemsprache auf Deutsch und Japanisch, A7 wiederholen | weiterhin nicht sichtbar |

## B. Performance (je 10 Durchläufe, Median)

| ID | Messung | Befehl |
|---|---|---|
| B1 | Kaltstart | `adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity` → `TotalTime` |
| B2 | Ruckler bei 60 s Wiedergabe | `adb shell dumpsys gfxinfo $PKG reset`, 60 s abspielen, `adb shell dumpsys gfxinfo $PKG` → "Janky frames" |
| B3 | Speicher nach 5 min Wiedergabe | `adb shell dumpsys meminfo $PKG` → TOTAL PSS (plus Prozess `webview_service`/Renderer) |
| B4 | Gleiche Messungen mit der alten App | Paket `com.access_company.twine4car.youtube` (nur auf arm64-Image) |

## C. Audio-Fokus und Medientasten

| ID | Schritt | Erwartung |
|---|---|---|
| C1 | Video läuft, `adb shell input keyevent KEYCODE_MEDIA_PAUSE` | pausiert |
| C2 | `adb shell input keyevent KEYCODE_MEDIA_PLAY` | läuft weiter |
| C3 | `adb shell input keyevent KEYCODE_MEDIA_NEXT` | nächstes Video (wenn YouTube eins anbietet) |
| C4 | `adb shell input keyevent KEYCODE_MEDIA_PREVIOUS` | springt an den Anfang |
| C5 | `adb shell dumpsys media_session` | Session "YtWrapper" mit Titel des Videos, Status PLAYING |
| C6 | Video läuft, andere Media-App starten (z. B. Radio/Musik im Emulator) | YouTube pausiert und startet nicht von selbst wieder |
| C7 | Video läuft, Navi-Ansage oder Anruf simulieren (Emulator: Extended Controls > Phone > Call) | YouTube pausiert, nach Auflegen läuft es von selbst weiter |
| C8 | `adb shell dumpsys audio \| grep -A15 "Audio Focus stack"` während C6/C7 | Fokus-Wechsel sichtbar |

## D. Fahrbeschränkung (nur Automotive-Image)

| ID | Schritt | Erwartung |
|---|---|---|
| D1 | Video läuft, Extended Controls > Car data: Gang D, Geschwindigkeit > 0 | Hinweis "Video ist während der Fahrt nicht verfügbar", Ton läuft weiter |
| D2 | Wieder P / Geschwindigkeit 0 | Hinweis verschwindet, Video sichtbar |
| D3 | D1 im Vollbild | Vollbild endet, Hinweis erscheint |

## E. Netz und Robustheit

| ID | Schritt | Erwartung |
|---|---|---|
| E1 | Flugmodus an, App starten | Hinweis "Keine Internetverbindung" |
| E2 | Flugmodus aus | YouTube lädt von selbst |
| E3 | Während Wiedergabe Netz weg und wieder da | kein Absturz, Hinweis kommt und geht |
| E4 | Renderer abschießen: `adb shell am crash` geht nicht für Renderer; stattdessen in Chrome `chrome://inspect` > Seite > Konsole `location.href='chrome://crash'` | App bleibt offen, YouTube lädt neu |
| E5 | App in den Hintergrund (Home), Video läuft | Ton läuft weiter |
| E6 | `adb logcat \| grep -E "ANR\|FATAL"` über alle Tests | leer |
