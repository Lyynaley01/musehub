package com.rizz.musehub

import android.content.Context
import android.webkit.JavascriptInterface

// jembatan dari JS muse ke native
class WatchBridge(private val accountId: String, private val ctx: Context) {
    @JavascriptInterface
    fun onDone(url: String, title: String) {
        val key = WatchStore.key(accountId, url)
        if (WatchStore.has(ctx, key)) Notifier.done(ctx, accountId, url, title)
    }
}

// script yang diinject ke halaman muse, ngecek kapan jawaban selesai
object WatchJs {
    const val SCRIPT = """
(function () {
  if (window.__mhWatch) return;
  window.__mhWatch = true;
  var started = Date.now(), lastMut = 0, active = false, wasBusy = false;
  function report() {
    try { MuseHub.onDone(location.href, document.title || ""); } catch (e) {}
  }
  new MutationObserver(function () {
    lastMut = Date.now();
    if (Date.now() - started > 5000) active = true;
  }).observe(document.documentElement, { subtree: true, childList: true, characterData: true });
  setInterval(function () {
    var s = window.__mhBusySel || "";
    if (s) {
      var b = !!document.querySelector(s);
      if (wasBusy && !b) report();
      wasBusy = b;
    } else if (active && Date.now() - lastMut > 6000) {
      active = false;
      report();
    }
  }, 1000);
})();
"""
}
