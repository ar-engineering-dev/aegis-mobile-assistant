package com.arengineering.aegis.android

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import com.arengineering.aegis.core.AvatarMode

/**
 * Avatar surface hosted by an Android Bubble (or opened by tapping
 * the AEGIS notification) when the optional overlay permission is
 * not granted. No SYSTEM_ALERT_WINDOW / restricted-settings needed.
 */
class AvatarActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val autoFinish = Runnable { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = runCatching {
            AvatarMode.valueOf(intent?.getStringExtra(EXTRA_MODE) ?: AvatarMode.IDLE.name)
        }.getOrDefault(AvatarMode.IDLE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(AegisAvatarView(this).apply {
            this.mode = mode
            layoutParams = LinearLayout.LayoutParams(360, 360)
            contentDescription = "AEGIS avatar face"
            setOnClickListener { finish() }
        })
        root.addView(TextView(this).apply {
            text = "AEGIS — say \"Aegis, ...\""
            textSize = 18f
        })
        setContentView(root)
        // Never trap the user in a full-screen avatar: auto-finish
        // after the same 20 s idle rule as the overlay.
        handler.postDelayed(autoFinish, AUTO_FINISH_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoFinish)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "avatar_mode"
        const val AUTO_FINISH_MS = 20_000L
    }
}
