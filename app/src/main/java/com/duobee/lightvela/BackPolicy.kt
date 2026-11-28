package com.duobee.lightvela

/**
 * 返回键逻辑：
 * - 错误页显示且网页可后退 → 后退；
 * - WebView 可后退 → 后退；
 * - 否则第一次按返回提示「再按一次退出」，[EXIT_WINDOW_MS] 内再按一次才退出。
 */
object BackPolicy {
    const val EXIT_WINDOW_MS = 2_000L

    enum class Action { GO_BACK, CONFIRM_EXIT, EXIT }

    fun decide(canGoBack: Boolean, lastBackPressAtMs: Long, nowMs: Long): Action = when {
        canGoBack -> Action.GO_BACK
        lastBackPressAtMs > 0 && nowMs - lastBackPressAtMs in 0..EXIT_WINDOW_MS -> Action.EXIT
        else -> Action.CONFIRM_EXIT
    }
}
