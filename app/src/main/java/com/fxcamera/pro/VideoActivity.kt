package com.fxcamera.pro

import android.content.ContentValues
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.nio.ByteBuffer

class VideoActivity : ComponentActivity() {
    private lateinit var player: VideoView
    private lateinit var startBar: SeekBar
    private lateinit var endBar: SeekBar
    private var source: Uri? = null

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) {
            source = it
            player.setVideoURI(it)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = column()
        row(root, button("Open") { pick.launch("video/*") },
            button("Play / pause") { if (player.isPlaying) player.pause() else player.start() },
            button("Save trim") { trim() })
        player = VideoView(this)
        root.addView(player, LinearLayout.LayoutParams(-1, 0, 1f))
        startBar = slider(root, "Start", 1, 0) { player.seekTo(it) }
        endBar = slider(root, "End", 1, 1) { player.seekTo(it) }
        player.setOnPreparedListener {
            startBar.max = player.duration
            endBar.max = player.duration
            startBar.progress = 0
            endBar.progress = player.duration
            player.seekTo(1)
        }
        setContentView(root)
    }

    private fun trim() {
        val uri = source ?: return toast("Open a video first")
        val from = startBar.progress * 1000L
        val to = endBar.progress * 1000L
        if (to <= from) return toast("End must be after start")
        toast("Trimming")
        Thread {
            val ok = runCatching { copy(uri, from, to) }.isSuccess
            runOnUiThread { toast(if (ok) "Trimmed copy saved" else "Could not trim this video") }
        }.start()
    }

    // Copies samples without re-encoding, so the start snaps to the previous keyframe.
    private fun copy(uri: Uri, from: Long, to: Long) {
        val values = ContentValues()
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "FX_trim_${System.currentTimeMillis()}")
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/FXCameraPro")
        val target = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
        val input = MediaExtractor()
        try {
            input.setDataSource(this, uri, null)
            val meta = MediaMetadataRetriever()
            meta.setDataSource(this, uri)
            val degrees = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            meta.release()
            contentResolver.openFileDescriptor(target, "rw")!!.use { file ->
                val muxer = MediaMuxer(file.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    val tracks = HashMap<Int, Int>()
                    for (i in 0 until input.trackCount) {
                        val format = input.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                            input.selectTrack(i)
                            tracks[i] = muxer.addTrack(format)
                        }
                    }
                    muxer.setOrientationHint(degrees)
                    muxer.start()
                    input.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    val first = input.sampleTime
                    val buffer = ByteBuffer.allocate(8 * 1024 * 1024)
                    val info = MediaCodec.BufferInfo()
                    while (true) {
                        val size = input.readSampleData(buffer, 0)
                        val time = input.sampleTime
                        if (size < 0 || time > to) break
                        val track = tracks[input.sampleTrackIndex]
                        if (track != null) {
                            val key = if (input.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                            info.set(0, size, (time - first).coerceAtLeast(0), key)
                            muxer.writeSampleData(track, buffer, info)
                        }
                        input.advance()
                    }
                    muxer.stop()
                } finally {
                    muxer.release()
                }
            }
        } catch (e: Exception) {
            contentResolver.delete(target, null, null)
            throw e
        } finally {
            input.release()
        }
    }
}
