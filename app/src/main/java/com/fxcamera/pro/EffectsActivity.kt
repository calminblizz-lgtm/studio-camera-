package com.fxcamera.pro

import android.content.ContentValues
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.random.Random

class EffectsActivity : ComponentActivity() {
    private lateinit var view: ImageView
    private val history = mutableListOf<Bitmap>()
    private var busy = false
    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) load(it) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = column()
        row(root, button("Open") { pick.launch("image/*") }, button("Undo") { undo() }, button("Save copy") { save() })
        view = ImageView(this)
        root.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        val effects = listOf<Pair<String, (Bitmap) -> Bitmap>>(
            "Soft blur" to { b -> resample(b, 6, true) },
            "Pixel art" to { b -> resample(b, 16, false) },
            "Sharpen" to { b -> convolve(b, intArrayOf(0, -1, 0, -1, 5, -1, 0, -1, 0), 0) },
            "Emboss" to { b -> convolve(b, intArrayOf(-2, -1, 0, -1, 1, 1, 0, 1, 2), 0) },
            "Outline" to { b -> convolve(b, intArrayOf(-1, -1, -1, -1, 8, -1, -1, -1, -1), 0) },
            "Vignette" to { b -> vignette(b) },
            "Grain" to { b -> pixels(b) { c -> shift(c, Random.nextInt(-25, 26)) } },
            "Posterise" to { b -> pixels(b) { c -> Color.rgb(Color.red(c) / 64 * 85, Color.green(c) / 64 * 85, Color.blue(c) / 64 * 85) } },
            "Mirror" to { b ->
                val m = Matrix()
                m.postScale(-1f, 1f)
                Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
            })
        effects.chunked(3).forEach { group ->
            row(root, *group.map { effect -> button(effect.first) { applyEffect(effect.second) } }.toTypedArray())
        }
        setContentView(root)
    }

    private fun load(uri: Uri) {
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 1600) d.setTargetSize(info.size.width * 1600 / big, info.size.height * 1600 / big)
            }
        }.onSuccess {
            history.clear()
            history.add(it)
            view.setImageBitmap(it)
        }.onFailure { toast("Could not open photo") }
    }

    private fun applyEffect(effect: (Bitmap) -> Bitmap) {
        val source = history.lastOrNull() ?: return toast("Open a photo first")
        if (busy) return
        busy = true
        Thread {
            val result = runCatching { effect(source) }
            runOnUiThread {
                busy = false
                result.onSuccess {
                    history.add(it)
                    if (history.size > 6) history.removeAt(1)
                    view.setImageBitmap(it)
                }.onFailure { toast("Effect failed") }
            }
        }.start()
    }

    private fun undo() {
        if (busy || history.size < 2) return
        history.removeAt(history.lastIndex)
        view.setImageBitmap(history.last())
    }

    private fun resample(b: Bitmap, factor: Int, smooth: Boolean): Bitmap {
        val small = Bitmap.createScaledBitmap(b, maxOf(1, b.width / factor), maxOf(1, b.height / factor), true)
        return Bitmap.createScaledBitmap(small, b.width, b.height, smooth)
    }

    private fun shift(c: Int, n: Int) = Color.rgb(
        (Color.red(c) + n).coerceIn(0, 255), (Color.green(c) + n).coerceIn(0, 255), (Color.blue(c) + n).coerceIn(0, 255))

    private fun pixels(b: Bitmap, change: (Int) -> Int): Bitmap {
        val data = IntArray(b.width * b.height)
        b.getPixels(data, 0, b.width, 0, 0, b.width, b.height)
        for (i in data.indices) data[i] = change(data[i])
        return Bitmap.createBitmap(data, b.width, b.height, Bitmap.Config.ARGB_8888)
    }

    private fun convolve(b: Bitmap, kernel: IntArray, offset: Int): Bitmap {
        val w = b.width
        val h = b.height
        val input = IntArray(w * h)
        b.getPixels(input, 0, w, 0, 0, w, h)
        val output = input.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            var r = offset
            var g = offset
            var bl = offset
            for (k in 0..8) {
                val c = input[(y + k / 3 - 1) * w + x + k % 3 - 1]
                r += Color.red(c) * kernel[k]
                g += Color.green(c) * kernel[k]
                bl += Color.blue(c) * kernel[k]
            }
            output[y * w + x] = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), bl.coerceIn(0, 255))
        }
        return Bitmap.createBitmap(output, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun vignette(b: Bitmap): Bitmap {
        val out = b.copy(Bitmap.Config.ARGB_8888, true)
        val paint = Paint()
        paint.shader = RadialGradient(b.width / 2f, b.height / 2f, maxOf(b.width, b.height) * 0.7f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, 0xDD000000.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        Canvas(out).drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), paint)
        return out
    }

    private fun save() {
        val b = history.lastOrNull() ?: return toast("Open a photo first")
        runCatching {
            val values = ContentValues()
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, "FX_effect_${System.currentTimeMillis()}")
            values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/FXCameraPro")
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            contentResolver.openOutputStream(uri)!!.use { check(b.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        }.onSuccess { toast("Saved") }.onFailure { toast("Save failed") }
    }
}
