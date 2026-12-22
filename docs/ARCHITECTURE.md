# Architektur

```
MainActivity ─┬─ WebView (System-WebView, m.youtube.com)
              │    └─ assets/inject/youtube.js + youtube.css (document start, nur https://m.youtube.com)
              ├─ PageBridge ──────────── einzige Verbindung Native ↔ Seite
              │    ├─ Seite → Native: WebMessageListener "ytwBridge" (JSON-Events "state")
              │    └─ Native → Seite: window.__ytw.cmd(name, arg)
              ├─ AudioFocusController ── AudioFocusRequest, rein callback-basiert
              ├─ MediaSessionController ─ MediaSessionCompat (Lenkradtasten, System-UI)
              ├─ DrivingRestrictionController ─ CarUxRestrictionsManager (nur AAOS)
              ├─ ConnectivityController ─ NetworkCallback (validiertes Netz)
              └─ SessionStore ─────────── DataStore, letzte URL (12 h)
```

## Regeln

1. **Nichts Blockierendes auf dem Main-Thread.** Debug-Builds aktivieren StrictMode (Log).
2. **YouTube-Anpassungen zuerst per CSS.** CSS kommt per `adoptedStyleSheets` schon vor dem ersten Rendern rein.
3. **Kein MutationObserver.** Wiedergabe-Events (`play`, `pause`, `playing`, `seeked` …) werden einmal auf `document` in der Capture-Phase abgefangen. Das deckt auch Video-Elemente ab, die YouTube später erzeugt.
4. **Next/Previous** ruft die Media-Session-Handler auf, die YouTube selbst registriert (gleiches Verhalten wie eine Hardware-Medientaste).
5. **Keine `addJavascriptInterface`.** Die Bridge ist per Origin auf `https://m.youtube.com` und den Main-Frame beschränkt.
6. **Renderer-Absturz** (`onRenderProcessGone`) baut die WebView neu auf, statt die App zu beenden.
7. **Hintergrund-Audio:** Renderer-Priorität bleibt hoch, die WebView wird beim Verlassen nur pausiert, wenn nichts läuft.

## Audio-Fokus

| Ereignis | Verhalten |
|---|---|
| Wiedergabe startet | Fokus anfordern (`AUDIOFOCUS_GAIN`); bei Ablehnung pausieren, bei `DELAYED` später starten |
| `LOSS` (andere Media-App) | pausieren, nicht automatisch fortsetzen |
| `LOSS_TRANSIENT` (Navi-Ansage, Telefon) | pausieren, bei `GAIN` fortsetzen, wenn vorher lief |
| `LOSS_TRANSIENT_CAN_DUCK` | Lautstärke auf 20 %, bei `GAIN` zurück |
| Nutzer pausiert | Fokus nach 30 s freigeben |

## Selektoren (youtube.css)

Alle YouTube-spezifischen Selektoren stehen in `app/src/main/assets/inject/youtube.css`. Wenn YouTube etwas ändert, wird nur diese Datei angepasst. Prüfen am Emulator mit `chrome://inspect` in Chrome auf dem Mac (WebView-Debugging ist in Debug-Builds an).
