/*
 * Injected at document start into https://m.youtube.com (main frame only).
 *
 * Design rules (see docs/ARCHITECTURE.md):
 *  - No MutationObserver. Media events are captured once on `document` (capture phase),
 *    which also covers <video> elements YouTube creates later.
 *  - CSS goes in via adoptedStyleSheets, which works before <html> exists, so nothing flashes.
 *  - Native side talks to the page only through window.__ytw.cmd(...);
 *    the page talks to native only through the ytwBridge web message listener.
 */
(() => {
  'use strict';
  if (window.__ytw) return;

  const CSS = __YTW_CSS__;
  const MAX_QUALITY = __YTW_MAX_QUALITY__;

  // ---- CSS ---------------------------------------------------------------
  try {
    const sheet = new CSSStyleSheet();
    sheet.replaceSync(CSS);
    document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
  } catch (e) {
    document.addEventListener('DOMContentLoaded', () => {
      const s = document.createElement('style');
      s.textContent = CSS;
      document.head.appendChild(s);
    }, { once: true });
  }

  // ---- Background audio --------------------------------------------------
  // m.youtube.com stops the player when the page becomes hidden. Keep the page "visible" so audio
  // continues while another app is in front; the native side decides when playback must stop.
  try {
    const proto = Document.prototype;
    Object.defineProperty(proto, 'hidden', { configurable: true, get: () => false });
    Object.defineProperty(proto, 'visibilityState', { configurable: true, get: () => 'visible' });
    Object.defineProperty(proto, 'webkitHidden', { configurable: true, get: () => false });
    Object.defineProperty(proto, 'webkitVisibilityState', { configurable: true, get: () => 'visible' });
    const block = (e) => e.stopImmediatePropagation();
    for (const t of ['visibilitychange', 'webkitvisibilitychange']) {
      window.addEventListener(t, block, true);
      document.addEventListener(t, block, true);
    }
  } catch (e) { /* ignore */ }

  // ---- Bridge to native --------------------------------------------------
  const send = (type, data) => {
    try {
      if (window.ytwBridge) window.ytwBridge.postMessage(JSON.stringify(Object.assign({ type }, data)));
    } catch (e) { /* ignore */ }
  };

  // Android WebView does not expose navigator.mediaSession, so next/previous and metadata come from
  // YouTube's player API (#movie_player). If a future WebView supports the Media Session API, the
  // page's own handlers are captured as a fallback.
  const handlers = {};
  try {
    const ms = navigator.mediaSession;
    if (ms && typeof ms.setActionHandler === 'function') {
      const original = ms.setActionHandler.bind(ms);
      ms.setActionHandler = (action, handler) => {
        handlers[action] = handler || undefined;
        return original(action, handler);
      };
    }
  } catch (e) { /* ignore */ }

  const currentVideo = () => document.querySelector('video');
  const player = () => document.getElementById('movie_player');
  const hasPlayerFn = (fn) => { const p = player(); return !!p && typeof p[fn] === 'function'; };
  const callPlayer = (fn) => {
    if (!hasPlayerFn(fn)) return false;
    try { player()[fn](); return true; } catch (e) { return false; }
  };

  function videoData() {
    try { return hasPlayerFn('getVideoData') ? player().getVideoData() || {} : {}; } catch (e) { return {}; }
  }

  function snapshot(v) {
    const md = navigator.mediaSession && navigator.mediaSession.metadata;
    const vd = videoData();
    const art = md && md.artwork && md.artwork.length ? md.artwork[md.artwork.length - 1].src
      : vd.video_id ? `https://i.ytimg.com/vi/${vd.video_id}/hqdefault.jpg` : '';
    return {
      playing: !v.paused && !v.ended,
      positionMs: Math.round((v.currentTime || 0) * 1000),
      durationMs: isFinite(v.duration) ? Math.round(v.duration * 1000) : -1,
      rate: v.playbackRate || 1,
      title: (md && md.title) || vd.title || document.title.replace(/\s*-\s*YouTube\s*$/, ''),
      artist: (md && md.artist) || vd.author || '',
      artworkUrl: art,
      hasNext: !!handlers.nexttrack || hasPlayerFn('nextVideo'),
      hasPrevious: !!handlers.previoustrack || hasPlayerFn('previousVideo')
    };
  }

  // ---- Per-video tweaks --------------------------------------------------
  let unmuteDone = false;
  let qualityForSrc = '';

  function autoUnmute(v) {            // F14: YouTube mobile starts muted on autoplay
    if (unmuteDone || !v.muted) return;
    unmuteDone = true;
    const button = document.querySelector('.ytp-unmute');
    if (button && button.offsetParent !== null) button.click();
  }

  function limitQuality(v) {          // F3: cap resolution (default hd720)
    if (!MAX_QUALITY || qualityForSrc === v.currentSrc) return;
    qualityForSrc = v.currentSrc;
    try {
      const p = player();
      if (p && typeof p.setPlaybackQualityRange === 'function') {
        p.setPlaybackQualityRange(MAX_QUALITY, MAX_QUALITY);
      }
    } catch (e) { /* ignore */ }
  }

  const EVENTS = ['play', 'playing', 'pause', 'ended', 'seeked', 'loadedmetadata', 'ratechange', 'emptied'];
  EVENTS.forEach((name) => document.addEventListener(name, (e) => {
    const v = e.target;
    if (!(v instanceof HTMLVideoElement)) return;
    if (name === 'playing') { autoUnmute(v); limitQuality(v); }
    send('state', snapshot(v));
  }, true));

  // ---- Commands from native ----------------------------------------------
  window.__ytw = Object.freeze({
    cmd(name, arg) {
      const v = currentVideo();
      switch (name) {
        case 'play': if (v) v.play().catch(() => {}); break;
        case 'pause': if (v) v.pause(); break;
        case 'seekTo': if (v && isFinite(arg)) v.currentTime = Math.max(0, arg / 1000); break;
        case 'seekBy': if (v && isFinite(arg)) v.currentTime = Math.max(0, v.currentTime + arg / 1000); break;
        case 'next':
          if (handlers.nexttrack) handlers.nexttrack({ action: 'nexttrack' });
          else callPlayer('nextVideo');
          break;
        case 'previous':
          if (v && v.currentTime > 3) v.currentTime = 0;
          else if (handlers.previoustrack) handlers.previoustrack({ action: 'previoustrack' });
          else if (!callPlayer('previousVideo') && v) v.currentTime = 0;
          break;
        case 'report': if (v) send('state', snapshot(v)); break;
      }
    }
  });
})();
