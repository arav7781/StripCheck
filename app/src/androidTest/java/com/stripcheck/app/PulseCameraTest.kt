package com.stripcheck.app

import android.Manifest
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stripcheck.app.ml.PulseCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/** Opens the camera itself. Needs an emulator with a back camera, or a phone. */
@RunWith(AndroidJUnit4::class)
class PulseCameraTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun seesTheColourOfThePictures() {
        val cameras = context.getSystemService(CameraManager::class.java)
        assumeTrue(cameras.cameraIdList.any { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK })
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        // Someone changes their mind while the camera is still opening. It must be free again afterwards.
        val cancelled = PulseCamera(context)
        instrumentation.runOnMainSync { cancelled.start({ _, _, _, _ -> }, {}) }
        Thread.sleep(150)
        instrumentation.runOnMainSync { cancelled.stop() }
        repeat(2) { round -> // the second time shows that the first one gave the camera back
            val pictures = CopyOnWriteArrayList<List<Double>>()
            var failed = 0
            val camera = PulseCamera(context)
            instrumentation.runOnMainSync { camera.start({ t, r, g, b -> pictures += listOf(t, r, g, b) }, { failed++ }) }
            val end = System.currentTimeMillis() + 15_000
            while (pictures.size < 60 && failed == 0 && System.currentTimeMillis() < end) Thread.sleep(100)
            instrumentation.runOnMainSync { camera.stop() }
            println("Round $round: ${pictures.size} pictures, the last at ${pictures.lastOrNull()}")
            assertEquals(0, failed)
            assertTrue("${pictures.size} pictures", pictures.size >= 60)
            assertTrue(pictures.zipWithNext().all { (a, b) -> b[0] > a[0] })
            assertTrue(pictures.all { picture -> picture.drop(1).all { it > -60 && it < 330 } })
            Thread.sleep(500)
            val after = pictures.size
            Thread.sleep(700)
            assertEquals("no pictures after the end", after, pictures.size)
        }
    }
}
