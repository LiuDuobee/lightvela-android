package com.duobee.lightvela

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 壳内统一样式的对话框：标题 + 圆角内容区 + 右下角按钮。按钮点完先关框再回调。 */
object ShellDialog {
    fun show(
        context: Context,
        title: CharSequence,
        message: CharSequence? = null,
        content: View? = null,
        subtitle: CharSequence? = null,
        showIcon: Boolean = false,
        positive: CharSequence? = null,
        onPositive: (() -> Unit)? = null,
        negative: CharSequence? = null,
        onNegative: (() -> Unit)? = null,
        cancelable: Boolean = true,
    ): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_shell, null)
        view.findViewById<View>(R.id.dialog_icon).isVisible = showIcon
        view.findViewById<TextView>(R.id.dialog_title).text = title
        view.findViewById<TextView>(R.id.dialog_subtitle).apply {
            text = subtitle
            isVisible = subtitle != null
        }
        if (content != null) {
            view.findViewById<ViewGroup>(R.id.dialog_content).apply {
                removeAllViews()
                addView(content)
            }
        } else {
            view.findViewById<TextView>(R.id.dialog_message).text = message
        }
        val dialog = MaterialAlertDialogBuilder(context).setView(view).setCancelable(cancelable).create()
        fun bind(id: Int, label: CharSequence?, action: (() -> Unit)?) {
            view.findViewById<MaterialButton>(id).apply {
                isVisible = label != null
                text = label
                setOnClickListener {
                    dialog.dismiss()
                    action?.invoke()
                }
            }
        }
        bind(R.id.dialog_positive, positive, onPositive)
        bind(R.id.dialog_negative, negative, onNegative)
        dialog.show()
        return dialog
    }
}

/** 底栏弹出的菜单：圆角 16 的卡片，内边距 4，行圆角 12。 */
class ShellMenu(private val anchor: View) {
    class Item(val label: CharSequence, val checked: Boolean = false, val onClick: () -> Unit)

    fun show(items: List<Item>) {
        val context = anchor.context
        val res = context.resources
        val inflater = LayoutInflater.from(context)
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = res.getDimensionPixelSize(R.dimen.menu_min_width)
        }
        // 窗口矮（横屏 / 分屏）放不下全部菜单项时可以滚动
        val card = ScrollView(context).apply {
            setBackgroundResource(R.drawable.bg_card)
            val pad = res.getDimensionPixelSize(R.dimen.space_4)
            setPadding(pad, pad, pad, pad)
            elevation = res.getDimension(R.dimen.space_8)
            addView(list)
        }
        val gap = res.getDimensionPixelSize(R.dimen.space_8)
        // 外面留 8dp，给阴影留位置
        val frame = LinearLayout(context).apply {
            setPadding(gap, gap, gap, gap)
            clipToPadding = false
            addView(card)
        }
        val popup = PopupWindow(frame, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            animationStyle = R.style.ShellMenuAnim
        }
        items.forEach { item ->
            val row = inflater.inflate(R.layout.item_menu, list, false) as TextView
            row.text = item.label
            if (item.checked) row.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_check, 0)
            row.setOnClickListener {
                popup.dismiss()
                item.onClick()
            }
            list.addView(row)
        }
        // 贴着触发按钮的上沿、右对齐弹出；量好尺寸自己定位，底栏下方没有空间
        frame.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val at = IntArray(2).also(anchor::getLocationInWindow)
        val x = (at[0] + anchor.width - frame.measuredWidth).coerceAtLeast(0)
        val top = ViewCompat.getRootWindowInsets(anchor)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val height = frame.measuredHeight.coerceAtMost(at[1] - top)
        popup.height = height
        val y = at[1] - height
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
    }
}
