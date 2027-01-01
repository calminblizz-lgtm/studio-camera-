package com.fxcamera.pro

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.MediaStore
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var preview: PreviewView
    private lateinit var grid: View
    private lateinit var shutter: Button
    private lateinit var exposure: SeekBar
    private var camera: Camera? = null
    private var photo: ImageCapture? = null
    private var video: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var countdown: CountDownTimer? = null
    private var front = false
    private var videoMode = false
    private var busy = false
    private var flash = false
    private var timer = 0
    private var filter = 0
    private var skin = 0
    private var angle = Surface.ROTATION_0
    private val skins = listOf("Pro", "Cinematic", "Simple")
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("fx", MODE_PRIVATE) }
    private lateinit var sensor: OrientationEventListener

    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startCamera() else toast("Camera permission is required. Enable it in Settings.")
    }
    private val askAudio = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) toast("Video will be recorded without sound")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        skin = prefs.getInt("theme", 0)
        sensor = object : OrientationEventListener(this) {
            override fun onOrientationChanged(d: Int) {
                if (d == ORIENTATION_UNKNOWN) return
                angle = when (d) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                photo?.targetRotation = angle
            }
        }
        buildUi()
        if (granted(Manifest.permission.CAMERA)) startCamera() else askCamera.launch(Manifest.permission.CAMERA)
    }

    private fun buildUi() {
        val accent = intArrayOf(0xFFFFB300.toInt(), 0xFF26A69A.toInt(), 0xFF42A5F5.toInt())[skin]
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.BLACK)
        root.fitsSystemWindows = true
        fun button(text: String, click: (Button) -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(accent)
            setOnClickListener { click(this) }
        }
        fun row(vararg views: View) {
            val line = LinearLayout(this)
            views.forEach { line.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
            root.addView(line)
        }

        val top = mutableListOf<View>(
            button(if (flash) "Flash on" else "Flash off") {
                flash = !flash
                it.text = if (flash) "Flash on" else "Flash off"
                applyFlash()
            },
            button("Theme: ${skins[skin]}") {
                if (recording != null) return@button
                countdown?.cancel()
                countdown = null
                skin = (skin + 1) % skins.size
                prefs.edit().putInt("theme", skin).apply()
                buildUi()
                startCamera()
            })
        if (skin != 2) {
            top += button("Timer ${timer}s") {
                timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 }
                it.text = "Timer ${timer}s"
            }
            top += button("Grid") { grid.visibility = if (grid.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }
        row(*top.toTypedArray())

        preview = PreviewView(this)
        preview.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        grid = object : View(this) {
            val pen = Paint().apply { color = 0x88FFFFFF.toInt(); strokeWidth = 2f }
            override fun onDraw(c: Canvas) {
                for (i in 1..2) {
                    val x = width * i / 3f
                    val y = height * i / 3f
                    c.drawLine(x, 0f, x, height.toFloat(), pen)
                    c.drawLine(0f, y, width.toFloat(), y, pen)
                }
            }
        }
        grid.visibility = View.GONE
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val z = camera?.cameraInfo?.zoomState?.value ?: return true
                camera?.cameraControl?.setZoomRatio((z.zoomRatio * detector.scaleFactor).coerceIn(z.minZoomRatio, z.maxZoomRatio))
                return true
            }
        })
        preview.setOnTouchListener { v, e ->
            pinch.onTouchEvent(e)
            if (e.action == MotionEvent.ACTION_UP && e.eventTime - e.downTime < 200) {
                val point = preview.meteringPointFactory.createPoint(e.x, e.y)
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                v.performClick()
            }
            true
        }
        val frame = FrameLayout(this)
        frame.addView(preview)
        frame.addView(grid)
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        exposure = SeekBar(this)
        exposure.visibility = if (skin == 2) View.GONE else View.VISIBLE
        exposure.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                val range = camera?.cameraInfo?.exposureState?.exposureCompensationRange ?: return
                if (user) camera?.cameraControl?.setExposureCompensationIndex(range.lower + p)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(exposure)

        row(button("Filter: ${Filters.all[filter].first}") {
            filter = (filter + 1) % Filters.all.size
            it.text = "Filter: ${Filters.all[filter].first}"
            applyPreviewFilter()
        }, button(if (videoMode) "Mode: Video" else "Mode: Photo") {
            if (recording != null || countdown != null || busy) return@button
            videoMode = !videoMode
            it.text = if (videoMode) "Mode: Video" else "Mode: Photo"
            shutter.text = idleLabel()
            if (videoMode && !granted(Manifest.permission.RECORD_AUDIO)) askAudio.launch(Manifest.permission.RECORD_AUDIO)
            startCamera()
        })
        shutter = button(idleLabel()) { onShutter() }
        row(button("Gallery") {
            val uri = if (videoMode) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }.onFailure { toast("No gallery app found") }
        }, shutter, button("Flip") {
            if (recording != null) return@button
            front = !front
            startCamera()
        })
        setContentView(root)
        applyPreviewFilter()
    }

    private fun idleLabel() = if (videoMode) "Record" else "Capture"

    private fun applyPreviewFilter() {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(Filters.all[filter].second) }
        preview.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
    }

    private fun startCamera() {
        if (!granted(Manifest.permission.CAMERA)) return
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            provider.unbindAll()
            val view = Preview.Builder().build()
            view.setSurfaceProvider(preview.surfaceProvider)
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            photo = if (videoMode) null else ImageCapture.Builder().setTargetRotation(angle).build()
            video = if (videoMode) VideoCapture.withOutput(Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)))
                .build()) else null
            try {
                val use: UseCase = video ?: photo!!
                camera = provider.bindToLifecycle(this, selector, view, use)
                camera?.cameraInfo?.exposureState?.let {
                    val r = it.exposureCompensationRange
                    exposure.max = r.upper - r.lower
                    exposure.progress = it.exposureCompensationIndex - r.lower
                }
                applyFlash()
            } catch (e: Exception) {
                camera = null
                toast("This camera is not available")
            }
        }, mainExecutor)
    }

    private fun applyFlash() {
        photo?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        camera?.cameraControl?.enableTorch(flash && videoMode)
    }

    private fun onShutter() {
        val active = recording
        if (active != null) {
            active.stop()
            recording = null
            return
        }
        if (countdown != null) {
            countdown?.cancel()
            countdown = null
            shutter.text = idleLabel()
            return
        }
        if (busy) return
        if (timer == 0) {
            fire()
            return
        }
        countdown = object : CountDownTimer(timer * 1000L, 1000) {
            override fun onTick(ms: Long) { shutter.text = "${(ms + 999) / 1000}" }
            override fun onFinish() {
                countdown = null
                fire()
            }
        }.start()
    }

    private fun fire() {
        if (videoMode) record() else capture()
    }

    private fun values(type: String, folder: String, suffix: String = "") = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "FX_${System.currentTimeMillis()}$suffix")
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/FXCameraPro")
    }

    private fun record() {
        val capture = video ?: return
        capture.targetRotation = angle
        val out = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values("video/mp4", "Movies")).build()
        var pending = capture.output.prepareRecording(this, out)
        if (granted(Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()
        shutter.text = "Stop"
        recording = pending.start(mainExecutor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                shutter.text = idleLabel()
                toast(if (event.hasError()) "Recording error ${event.error}" else "Video saved")
            }
        }
    }

    private fun capture() {
        val capture = photo ?: return
        busy = true
        shutter.text = "Saving"
        val index = filter
        val mirror = front
        capture.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val result = runCatching {
                    val raw = image.toBitmap()
                    val m = Matrix()
                    m.postRotate(image.imageInfo.rotationDegrees.toFloat())
                    if (mirror) m.postScale(-1f, 1f)
                    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                    save(upright, "")
                    if (index != 0) {
                        val out = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
                        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(Filters.all[index].second) }
                        Canvas(out).drawBitmap(upright, 0f, 0f, paint)
                        save(out, "_filtered")
                    }
                }
                image.close()
                done(if (result.isSuccess) "Photo saved" else "Save failed")
            }
            override fun onError(exception: ImageCaptureException) {
                done("Capture failed")
            }
        })
    }

    private fun save(bitmap: Bitmap, suffix: String) {
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values("image/jpeg", "Pictures", suffix))!!
        contentResolver.openOutputStream(uri)!!.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
    }

    private fun done(message: String) {
        runOnUiThread {
            busy = false
            shutter.text = idleLabel()
            toast(message)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (event.repeatCount == 0) onShutter()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        sensor.enable()
    }

    override fun onStop() {
        sensor.disable()
        countdown?.cancel()
        countdown = null
        recording?.stop()
        recording = null
        shutter.text = idleLabel()
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
