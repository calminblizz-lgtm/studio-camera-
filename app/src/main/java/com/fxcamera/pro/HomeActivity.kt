package com.fxcamera.pro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.activity.ComponentActivity

class HomeActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = column()
        root.gravity = Gravity.CENTER
        val heading = TextView(this)
        heading.text = "FX Camera Pro"
        heading.textSize = 28f
        heading.setTextColor(Color.WHITE)
        heading.gravity = Gravity.CENTER
        root.addView(heading)
        listOf(
            "Camera" to MainActivity::class.java,
            "Photo editor" to EditorActivity::class.java,
            "Creative effects" to EffectsActivity::class.java,
            "Video studio" to VideoActivity::class.java,
            "Tools" to ToolsActivity::class.java
        ).forEach { (label, screen) ->
            row(root, button(label) { startActivity(Intent(this, screen)) })
        }
        setContentView(root)
    }
}
