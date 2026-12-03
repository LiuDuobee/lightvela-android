package com.duobee.lightvela

/**
 * 记录最近主框架请求用的 HTTP 方法（URL → 方法）。
 *
 * DownloadListener 只给 URL，系统 DownloadManager 总是用 GET 重新请求；表单 POST 直接返回附件时，
 * 用它判断这个下载 URL 是不是 POST 出来的，从而提示用户而不是悄悄改成 GET。
 * shouldInterceptRequest 在后台线程调用，所以加锁。
 */
class MainFrameMethods(private val capacity: Int = 32) {
    private val methods = object : LinkedHashMap<String, String>(16, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > capacity
    }

    @Synchronized
    fun record(url: String, method: String?) {
        val key = key(url)
        methods.remove(key)
        methods[key] = (method ?: "GET").uppercase()
    }

    @Synchronized
    fun isPost(url: String): Boolean = methods[key(url)] == "POST"

    private fun key(url: String) = url.substringBefore('#')
}
