package com.stripcheck.app.ml

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.util.Size

/** Where the colour of the fingertip comes from. The tests bring a finger of their own. */
interface PulseSource {
    /** Both are called on the main thread. [onPicture] gets seconds, and the average red, green and blue from 0 to 255. */
    fun start(onPicture: (t: Double, r: Double, g: Double, b: Double) -> Unit, onFail: () -> Unit)
    fun stop()
}

/**
 * The back camera with the flash on, at about 30 small pictures a second. Only the average colour of each picture is used, and no picture
 * is kept or sent. Brightness and white balance are locked after a moment, so that the camera's own corrections do not look like a pulse.
 *
 * Everything about the camera happens on the worker thread, one thing after the other.
 */
class PulseCamera(context: Context) : PulseSource {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("pulse").apply { start() }
    private val worker = Handler(thread.looper)
    private var device: CameraDevice? = null
    private var reader: ImageReader? = null
    private var first = -1L
    private var tries = 0
    @Volatile private var stopped = false
    private lateinit var onPicture: (Double, Double, Double, Double) -> Unit
    private lateinit var onFail: () -> Unit

    override fun start(onPicture: (t: Double, r: Double, g: Double, b: Double) -> Unit, onFail: () -> Unit) {
        this.onPicture = onPicture
        this.onFail = onFail
        worker.post { attempt { open() } }
    }

    @SuppressLint("MissingPermission") // the page asks for it, and attempt() catches it
    private fun open() {
        val mine = tries
        fun <T> about(id: String, key: CameraCharacteristics.Key<T>): T? = cameras.getCameraCharacteristics(id).get(key)
        val back = cameras.cameraIdList.filter { about(it, CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
        val id = back.firstOrNull { about(it, CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: back.firstOrNull() ?: return giveUp(null)
        val sizes = about(id, CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
        // A small picture is plenty for an average colour.
        val size = sizes.filter { it.width >= 240 && it.height >= 160 }.minByOrNull { it.width * it.height } ?: Size(320, 240)
        val speed = about(id, CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty().filter { it.upper == 30 }.maxByOrNull { it.lower }
        val pictures = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 3)
        reader = pictures
        pictures.setOnImageAvailableListener({ it.acquireLatestImage()?.use(::look) }, worker)

        fun CameraCaptureSession.watch(lock: Boolean) = attempt(mine) {
            val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            request.addTarget(pictures.surface)
            if (about(id, CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) request.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
            if (speed != null) request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, speed)
            request.set(CaptureRequest.CONTROL_AE_LOCK, lock)
            request.set(CaptureRequest.CONTROL_AWB_LOCK, lock)
            setRepeatingRequest(request.build(), null, worker)
        }

        val sessions = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                session.watch(lock = false)
                worker.postDelayed({ session.watch(lock = true) }, LOCK_AFTER_MS)
            }

            override fun onConfigureFailed(session: CameraCaptureSession) = fail(null, mine)
        }
        cameras.openCamera(
            id,
            object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (stopped || mine != tries) return camera.close()
                    device = camera
                    @Suppress("DEPRECATION") // the newer call needs Android 9
                    attempt(mine) { camera.createCaptureSession(listOf(pictures.surface), sessions, worker) }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    fail(null, mine)
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    fail(IllegalStateException("Camera error $error"), mine)
                }
            },
            worker,
        )
    }

    /** The camera can be taken away at any moment, by a call or another app. [mine] is the try that the work belongs to. */
    private fun attempt(mine: Int = tries, work: () -> Unit) {
        if (stopped || mine != tries) return
        try {
            work()
        } catch (e: CameraAccessException) {
            fail(e, mine)
        } catch (e: IllegalStateException) {
            fail(e, mine)
        } catch (e: IllegalArgumentException) {
            fail(e, mine)
        } catch (e: SecurityException) {
            giveUp(e)
        }
    }

    /** The average colour of the middle of the picture. */
    private fun look(image: Image) {
        val (bright, blueish, reddish) = image.planes
        var y = 0L
        var u = 0L
        var v = 0L
        var count = 0
        for (row in image.height / 4 until image.height * 3 / 4 step 4) for (column in image.width / 4 until image.width * 3 / 4 step 4) {
            y += bright.at(row, column)
            u += blueish.at(row / 2, column / 2)
            v += reddish.at(row / 2, column / 2)
            count++
        }
        if (count == 0) return
        val light = y.toDouble() / count
        val cb = u.toDouble() / count - 128
        val cr = v.toDouble() / count - 128
        if (first < 0) first = image.timestamp
        val t = (image.timestamp - first) / 1e9
        main.post { if (!stopped) onPicture(t, light + 1.402 * cr, light - 0.344 * cb - 0.714 * cr, light + 1.772 * cb) }
    }

    private fun Image.Plane.at(row: Int, column: Int) = buffer.get(row * rowStride + column * pixelStride).toInt() and 0xFF

    /** Android reports one failed start twice, so only the first report of a try counts. */
    private fun fail(e: Exception?, mine: Int) {
        if (stopped || mine != tries) return
        // Right after a measurement, or after another app, the camera may still be on its way back.
        if (first < 0 && ++tries < MAX_TRIES) {
            Log.i("StripCheck", "The camera did not start, trying again", e)
            free()
            worker.postDelayed({ attempt { open() } }, AGAIN_AFTER_MS)
        } else giveUp(e)
    }

    private fun giveUp(e: Exception?) {
        if (stopped) return
        Log.w("StripCheck", "The camera cannot read the pulse", e)
        stop()
        main.post { onFail() }
    }

    override fun stop() {
        if (stopped) return
        stopped = true
        worker.post { free() }
        // A camera that is still opening reports a moment later, and is closed then.
        worker.postDelayed({ thread.quitSafely() }, LINGER_MS)
    }

    private fun free() {
        device?.close() // turns the flash off, too
        device = null
        reader?.close()
        reader = null
    }

    private companion object {
        const val LOCK_AFTER_MS = 1500L
        const val AGAIN_AFTER_MS = 700L
        const val MAX_TRIES = 4
        const val LINGER_MS = 5000L
    }
}
