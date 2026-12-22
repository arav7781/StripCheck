package com.stripcheck.app.ui.screens

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stripcheck.app.ml.PhotoReader
import com.stripcheck.app.ml.PhotoReading
import com.stripcheck.app.ml.StripFields
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** From a photo, a code or typing to the details the user confirms. Scan and chat both use it. */
class StripCapture(private val photos: PhotoReader, private val scope: CoroutineScope) {
    /** The photo being read. */
    var reading by mutableStateOf<Uri?>(null)
        private set

    /** What the confirm sheet shows. */
    var confirm by mutableStateOf<PhotoReading?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    private var job: Job? = null

    val busy get() = reading != null || confirm != null

    fun read(photo: Uri) {
        failed = false
        reading = photo
        job = scope.launch {
            val result = photos.read(photo)
            reading = null
            if (result == null) failed = true else confirm = result
        }
    }

    fun code(fields: StripFields) {
        confirm = PhotoReading(null, listOf(fields))
    }

    fun type() {
        failed = false
        confirm = PhotoReading(null, listOf(StripFields()))
    }

    fun photoFailed() {
        failed = true
    }

    fun close() {
        job?.cancel()
        reading = null
        confirm = null
        failed = false
    }
}
