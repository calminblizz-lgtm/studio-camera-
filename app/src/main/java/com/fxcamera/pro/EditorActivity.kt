package com.fxcamera.pro

import android.app.AlertDialog
import android.content.ContentValues
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class EditorActivity : ComponentActivity() {
    private lateinit var view: ImageView
    private var original: Bitmap? = null
    private var current: Bitmap? = null
    private var bright = 0
    private var contrast = 100
    private var saturation = 100
    private var filter = 0
    private val bars = mutableListOf<SeekBar>()

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) load(it) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = column()
        row(root, button("Open") { pick.launch("image/*") }, button("Save copy") { save() }, button("Reset") { reset() })
        view = ImageView(this)
        root.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        bars += slider(root, "Brightness", 160, 80) { bright = it - 80; update() }
        bars += slider(root, "Contrast", 200, 100) { contrast = it; update() }
        bars += slider(root, "Saturation", 200, 100) { saturation = it; update() }
        row(root, button("Rotate") { rotate() }, button("Crop 1:1") { crop(1f) },
            button("4:5") { crop(0.8f) }, button("16:9") { crop(16f / 9f) })
        row(root, button("Search filters") { chooseFilter() })
        setContentView(root)
    }

    private fun load(uri: Uri) {
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 3000) d.setTargetSize(info.size.width * 3000 / big, info.size.height * 3000 / big)
            }
        }.onSuccess { original = it; reset() }.onFailure { toast("Could not open photo") }
    }

    private fun reset() {
        current = original
        filter = 0
        bars[0].progress = 80
        bars[1].progress = 100
        bars[2].progress = 100
        view.setImageBitmap(current)
        update()
    }

    private fun matrix(): ColorMatrix {
        val m = ColorMatrix()
        m.setSaturation(saturation / 100f)
        val c = contrast / 100f
        val t = 128f * (1 - c) + bright
        m.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f)))
        m.postConcat(Filters.all[filter].second)
        return m
    }

    private fun update() { view.colorFilter = ColorMatrixColorFilter(matrix()) }

    private fun rotate() {
        val b = current ?: return
        val m = Matrix()
        m.postRotate(90f)
        current = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        view.setImageBitmap(current)
    }

    private fun crop(ratio: Float) {
        val b = current ?: return
        val w = minOf(b.width, (b.height * ratio).toInt())
        val h = minOf(b.height, (w / ratio).toInt())
        current = Bitmap.createBitmap(b, (b.width - w) / 2, (b.height - h) / 2, w, h)
        view.setImageBitmap(current)
    }

    private fun chooseFilter() {
        val names = Filters.all.map { it.first }
        val box = column()
        val search = EditText(this)
        search.hint = "Search"
        val list = ListView(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names.toMutableList())
        list.adapter = adapter
        box.addView(search)
        box.addView(list)
        val dialog = AlertDialog.Builder(this).setView(box).show()
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) {
                adapter.clear()
                adapter.addAll(names.filter { it.contains(s.toString(), true) })
            }
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
        })
        list.setOnItemClickListener { _, _, i, _ ->
            filter = names.indexOf(adapter.getItem(i))
            update()
            dialog.dismiss()
        }
    }

    private fun save() {
        val b = current ?: return toast("Open a photo first")
        runCatching {
            val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
            val paint = Paint()
            paint.colorFilter = ColorMatrixColorFilter(matrix())
            Canvas(out).drawBitmap(b, 0f, 0f, paint)
            val values = ContentValues()
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, "FX_edit_${System.currentTimeMillis()}")
            values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/FXCameraPro")
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            contentResolver.openOutputStream(uri)!!.use { check(out.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        }.onSuccess { toast("Saved") }.onFailure { toast("Save failed") }
    }
}
