package com.fxcamera.pro

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.widget.*

fun Activity.column(): LinearLayout {
    val root = LinearLayout(this)
    root.orientation = LinearLayout.VERTICAL
    root.setBackgroundColor(Color.BLACK)
    root.fitsSystemWindows = true
    return root
}

fun Activity.button(label: String, click: () -> Unit): Button {
    val b = Button(this)
    b.text = label
    b.isAllCaps = false
    b.setOnClickListener { click() }
    return b
}

fun Activity.row(root: LinearLayout, vararg views: View) {
    val line = LinearLayout(this)
    views.forEach { line.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    root.addView(line)
}

fun Activity.slider(root: LinearLayout, label: String, max: Int, start: Int, change: (Int) -> Unit): SeekBar {
    val text = TextView(this)
    text.text = label
    text.setTextColor(Color.WHITE)
    val bar = SeekBar(this)
    bar.max = max
    bar.progress = start
    bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { change(p) }
        override fun onStartTrackingTouch(s: SeekBar) {}
        override fun onStopTrackingTouch(s: SeekBar) {}
    })
    root.addView(text)
    root.addView(bar)
    return bar
}

fun Activity.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
