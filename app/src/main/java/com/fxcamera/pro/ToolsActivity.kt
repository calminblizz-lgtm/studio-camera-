package com.fxcamera.pro

import android.content.ContentValues
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class ToolsActivity : ComponentActivity() {
    private val forPdf = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { list ->
        if (list.isNotEmpty()) work("PDF saved to Downloads") { makePdf(list) }
    }
    private val forClean = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { list ->
        if (list.isNotEmpty()) work("Clean copies saved") { list.forEach { clean(it) } }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = column()
        row(root, button("Photos to PDF") { forPdf.launch("image/*") })
        row(root, button("Compress and remove metadata") { forClean.launch("image/*") })
        setContentView(root)
    }

    private fun work(message: String, task: () -> Unit) {
        toast("Working")
        Thread {
            val ok = runCatching(task).isSuccess
            runOnUiThread { toast(if (ok) message else "Something went wrong") }
        }.start()
    }

    private fun read(uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val big = maxOf(info.size.width, info.size.height)
            if (big > 2048) d.setTargetSize(info.size.width * 2048 / big, info.size.height * 2048 / big)
        }

    private fun create(collection: Uri, name: String, type: String, folder: String): Uri {
        val values = ContentValues()
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        values.put(MediaStore.MediaColumns.MIME_TYPE, type)
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/FXCameraPro")
        return contentResolver.insert(collection, values)!!
    }

    private fun makePdf(list: List<Uri>) {
        val pdf = PdfDocument()
        try {
            list.forEachIndexed { i, uri ->
                val bitmap = read(uri)
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                val scale = minOf(595f / bitmap.width, 842f / bitmap.height)
                val w = bitmap.width * scale
                val h = bitmap.height * scale
                val box = RectF((595 - w) / 2, (842 - h) / 2, (595 + w) / 2, (842 + h) / 2)
                page.canvas.drawBitmap(bitmap, null, box, Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
            }
            val target = create(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "FX_scan_${System.currentTimeMillis()}.pdf", "application/pdf", "Download")
            contentResolver.openOutputStream(target)!!.use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

    // Re-encoding drops EXIF data such as location and camera details.
    private fun clean(uri: Uri) {
        val bitmap = read(uri)
        val target = create(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "FX_clean_${System.nanoTime()}", "image/jpeg", "Pictures")
        contentResolver.openOutputStream(target)!!.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it)) }
    }
}
