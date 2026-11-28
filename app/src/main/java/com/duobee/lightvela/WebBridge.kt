package com.duobee.lightvela

import org.json.JSONObject

/**
 * 只注入到 LightVela 官方页面（[ALLOWED_ORIGINS]）的辅助脚本，通过
 * WebViewCompat.addWebMessageListener 回传消息，不使用 addJavascriptInterface。
 * 作用仅限壳体验：
 * - 记录页面内滚动容器是否在顶部，避免聊天列表往上翻时误触下拉刷新；
 * - 支持 blob: 下载（读取页面自己生成的 Blob，回传给 App 保存到“下载”）。
 * 不读取、不回传任何表单/账号内容。
 */
object WebBridge {
    const val NAME = "LightVelaBridge"

    val ALLOWED_ORIGINS: Set<String> = setOf(
        "https://lightvela.com",
        "https://*.lightvela.com",
        "https://lightvela.ai",
        "https://*.lightvela.ai",
    )

    val DOCUMENT_START_SCRIPT: String = """
        (function () {
          if (window.__lvShell) return;
          window.__lvShell = true;
          function send(m) { try { if (window.$NAME) $NAME.postMessage(JSON.stringify(m)); } catch (e) {} }
          var lastTop = null;
          function report(t) { if (t !== lastTop) { lastTop = t; send({ type: 'scroll', atTop: t }); } }
          function isRoot(el) { return !el || el === document || el === document.documentElement || el === document.body; }
          document.addEventListener('scroll', function (e) {
            var el = e.target;
            report(isRoot(el) ? window.scrollY <= 0 : el.scrollTop <= 0);
          }, true);
          document.addEventListener('touchstart', function (e) {
            var el = e.target;
            while (el && el.nodeType === 1 && !isRoot(el)) {
              if (el.scrollHeight > el.clientHeight && el.scrollTop > 0) {
                var oy = getComputedStyle(el).overflowY;
                if (oy === 'auto' || oy === 'scroll' || oy === 'overlay') { report(false); return; }
              }
              el = el.parentElement;
            }
            report(window.scrollY <= 0);
          }, { capture: true, passive: true });
          document.addEventListener('click', function (e) {
            var a = e.target && e.target.closest ? e.target.closest('a[download]') : null;
            if (a) window.__lvDownloadName = a.getAttribute('download') || '';
          }, true);
          var origRevoke = URL.revokeObjectURL;
          URL.revokeObjectURL = function (u) { setTimeout(function () { origRevoke.call(URL, u); }, 60000); };
        })();
    """.trimIndent()

    fun blobDownloadScript(blobUrl: String, fallbackName: String): String {
        val u = JSONObject.quote(blobUrl)
        val n = JSONObject.quote(fallbackName)
        return """
            (function (u, n) {
              if (!window.$NAME) return 'nobridge';
              fetch(u).then(function (r) { return r.blob(); }).then(function (b) {
                var fr = new FileReader();
                fr.onloadend = function () {
                  $NAME.postMessage(JSON.stringify({ type: 'blob', name: window.__lvDownloadName || n, mime: b.type || '', data: fr.result }));
                  window.__lvDownloadName = '';
                };
                fr.readAsDataURL(b);
              }).catch(function (e) {
                $NAME.postMessage(JSON.stringify({ type: 'blobError', msg: String(e) }));
              });
              return 'ok';
            })($u, $n);
        """.trimIndent()
    }
}
