package com.duobee.lightvela

import android.animation.AnimatorInflater
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator

/** 壳 UI 的动效参数（纯数值，可单测）。 */
object MotionSpec {
    const val PRESS_SCALE = 0.96f
    const val PRESS_IN_MS = 80L
    const val PRESS_OUT_MS = 150L
    const val STAGGER_STEP_MS = 100L
    const val STAGGER_ITEM_MS = 200L
    const val STAGGER_TOTAL_MS = 500L
    const val STAGGER_RISE_DP = 12f

    /** 每项错开 100ms；项数多到总时长会超过 500ms 时，等比压缩间隔。 */
    fun staggerStep(count: Int): Long =
        if (count <= 1) 0L else minOf(STAGGER_STEP_MS, (STAGGER_TOTAL_MS - STAGGER_ITEM_MS) / (count - 1))

    fun staggerDelay(index: Int, count: Int): Long = index * staggerStep(count)
}

object Motion {
    /** 按下缩到 0.96、松手回弹；只改 scale，水波纹照常。 */
    fun pressable(view: View) {
        view.stateListAnimator = AnimatorInflater.loadStateListAnimator(view.context, R.animator.press_scale)
    }

    /** 入场错峰：每组淡入并上移 12dp。系统关闭动画时直接显示。 */
    fun stagger(groups: List<List<View>>) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        groups.forEachIndexed { index, group ->
            val delay = MotionSpec.staggerDelay(index, groups.size)
            group.forEach { view ->
                view.animate().cancel()
                view.alpha = 0f
                view.translationY = MotionSpec.STAGGER_RISE_DP * view.resources.displayMetrics.density
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(delay)
                    .setDuration(MotionSpec.STAGGER_ITEM_MS)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction {
                        view.alpha = 1f
                        view.translationY = 0f
                    }
            }
        }
    }
}
