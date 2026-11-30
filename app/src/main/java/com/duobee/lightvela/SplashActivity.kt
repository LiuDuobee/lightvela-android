package com.duobee.lightvela

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children

/** 启动页：纯色 + 应用名，停留 [SPLASH_MS]（≤1 秒），无广告。 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val next = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        if (savedInstanceState == null) {
            Motion.stagger(findViewById<ViewGroup>(R.id.splash_root).children.map { listOf(it) }.toList())
        }
        handler.postDelayed(next, SPLASH_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(next)
        super.onDestroy()
    }

    private companion object {
        const val SPLASH_MS = 600L
    }
}
