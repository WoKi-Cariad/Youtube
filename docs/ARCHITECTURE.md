# Architektur

```
MainActivity ─┬─ WebView (System-WebView, m.youtube.com)
              │    └─ assets/inject/youtube.js + youtube.css (document start, nur https://m.youtube.com)
              ├─ PageBridge ──────────── einzige Verbindung Native ↔ Seite
              │    ├─ Seite → Native: WebMessageListener "ytwBridge" (JSON-Events "state")
              │    └─ Native → Seite: window.__ytw.cmd(name, arg)
              ├─ MediaSessionController ─ MediaSessionCompat (Lenkradtasten, System-UI)
              ├─ DrivingRestrictionController ─ CarUxRestrictionsManager (nur AAOS)
              ├─ ConnectivityController ─ NetworkCallback (validiertes Netz)
              └─ SessionStore ─────────── DataStore, letzte URL (12 h)
```

## Regeln

1. **Nichts Blockierendes auf dem Main-Thread.** Debug-Builds aktivieren StrictMode (Log).
2. **YouTube-Anpassungen zuerst per CSS.** CSS kommt per `adoptedStyleSheets` schon vor dem ersten Rendern rein.
3. **Kein MutationObserver.** Wiedergabe-Events (`play`, `pause`, `playing`, `seeked` …) werden einmal auf `document` in der Capture-Phase abgefangen. Das deckt auch Video-Elemente ab, die YouTube später erzeugt.
4. **Next/Previous und Metadaten** kommen aus der Player-API von YouTube (`#movie_player`: `nextVideo`, `previousVideo`, `getVideoData`), weil die Android-WebView `navigator.mediaSession` nicht anbietet. Falls eine künftige WebView die Media Session API hat, werden YouTubes eigene Handler bevorzugt.
5. **Keine `addJavascriptInterface`.** Die Bridge ist per Origin auf `https://m.youtube.com` und den Main-Frame beschränkt.
6. **Renderer-Absturz** (`onRenderProcessGone`) baut die WebView neu auf, statt die App zu beenden.
7. **Hintergrund-Audio:** Renderer-Priorität bleibt hoch, die WebView wird beim Verlassen nur pausiert, wenn nichts läuft. `youtube.js` hält `document.visibilityState` auf `visible` und blockiert `visibilitychange`, weil m.youtube.com den Player sonst beim Verstecken stoppt.

## Audio-Fokus

Übernimmt die System-WebView selbst (Chromium `AudioFocusDelegate`, `USAGE_MEDIA`). Die App fordert **keinen** eigenen Fokus an: Zwei Fokus-Halter im selben Prozess nehmen sich den Fokus gegenseitig weg, die Wiedergabe würde direkt nach dem Start pausieren.

| Ereignis | Verhalten (WebView) |
|---|---|
| Wiedergabe startet | Fokus anfordern (`AUDIOFOCUS_GAIN`) |
| `LOSS` (andere Media-App) | pausieren, nicht automatisch fortsetzen |
| `LOSS_TRANSIENT` (Navi-Ansage, Telefon) | pausieren, bei `GAIN` fortsetzen |
| `LOSS_TRANSIENT_CAN_DUCK` | Lautstärke absenken, bei `GAIN` zurück |

## Selektoren (youtube.css)

Alle YouTube-spezifischen Selektoren stehen in `app/src/main/assets/inject/youtube.css`. Wenn YouTube etwas ändert, wird nur diese Datei angepasst. Prüfen am Emulator mit `chrome://inspect` in Chrome auf dem Mac (WebView-Debugging ist in Debug-Builds an).
