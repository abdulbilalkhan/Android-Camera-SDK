package com.appic.cameralib

import android.content.Context
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** Lifecycle-aware CameraX facade. The host app owns PreviewView and runtime permission flow. */
class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)
    @Volatile private var camera: Camera? = null
    @Volatile private var imageCapture: ImageCapture? = null
    @Volatile private var videoCapture: VideoCapture<Recorder>? = null
    @Volatile private var activeRecording: Recording? = null

    fun bindToLifecycle(
        owner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int = CameraSelector.LENS_FACING_BACK,
        enableVideo: Boolean = true,
        targetResolution: Size? = null,
        onBound: (Camera) -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            try {
                val provider = future.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                if (!provider.hasCamera(selector)) {
                    onError(IllegalStateException("Requested camera is not available"))
                    return@addListener
                }
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                targetResolution?.let { captureBuilder.setTargetResolution(it) }
                val stillCapture = captureBuilder.build()
                val useCases = mutableListOf<androidx.camera.core.UseCase>(preview, stillCapture)
                val recorderCapture = if (enableVideo) {
                    VideoCapture.withOutput(
                        Recorder.Builder().setQualitySelector(
                            QualitySelector.fromOrderedList(
                                listOf(Quality.FHD, Quality.HD, Quality.SD),
                                androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        ).build()
                    )
                } else null
                recorderCapture?.let { useCases.add(it) }
                provider.unbindAll()
                val bound = provider.bindToLifecycle(owner, selector, *useCases.toTypedArray())
                camera = bound
                imageCapture = stillCapture
                videoCapture = recorderCapture
                onBound(bound)
            } catch (error: Throwable) {
                onError(error)
            }
        }, mainExecutor)
    }

    fun takePhoto(outputFile: File, onSaved: (File) -> Unit, onError: (Throwable) -> Unit) {
        val capture = imageCapture
        if (capture == null) {
            onError(IllegalStateException("Camera is not bound. Call bindToLifecycle first."))
            return
        }
        outputFile.parentFile?.mkdirs()
        val options = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(options, mainExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) = onSaved(outputFile)
            override fun onError(exception: ImageCaptureException) = onError.invoke(exception)
        })
    }

    /** Starts silent video. Audio is opt-in and is not requested by this SDK. */
    fun startVideo(outputFile: File, onEvent: (VideoEvent) -> Unit) {
        val capture = videoCapture ?: throw IllegalStateException("Video capture is disabled or camera is not bound.")
        check(activeRecording == null) { "A video recording is already active." }
        outputFile.parentFile?.mkdirs()
        activeRecording = capture.output.prepareRecording(
            appContext, FileOutputOptions.Builder(outputFile).build()
        ).start(mainExecutor) { event ->
            when (event) {
                is androidx.camera.video.VideoRecordEvent.Start -> onEvent(VideoEvent.Started)
                is androidx.camera.video.VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) onEvent(VideoEvent.Failed(event.cause ?: RuntimeException("Video recording failed")))
                    else onEvent(VideoEvent.Saved(outputFile))
                }
                is androidx.camera.video.VideoRecordEvent.Status -> onEvent(VideoEvent.Progress(event.recordingStats.recordedDurationNanos))
            }
        }
    }

    fun stopVideo() { activeRecording?.stop() }

    fun setZoomRatio(ratio: Float) {
        val state = camera?.cameraInfo?.zoomState?.value ?: return
        camera?.cameraControl?.setZoomRatio(ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    fun setTorch(enabled: Boolean) { camera?.cameraControl?.enableTorch(enabled) }

    /** x and y are normalized coordinates in the PreviewView (0..1). */
    fun focusAt(previewView: PreviewView, x: Float, y: Float) {
        val width = previewView.width.toFloat().coerceAtLeast(1f)
        val height = previewView.height.toFloat().coerceAtLeast(1f)
        val factory = SurfaceOrientedMeteringPointFactory(width, height)
        val point = factory.createPoint(x.coerceIn(0f, 1f) * width, y.coerceIn(0f, 1f) * height)
        camera?.cameraControl?.startFocusAndMetering(
            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        )
    }

    fun release() {
        activeRecording?.stop()
        activeRecording = null
        camera = null
        imageCapture = null
        videoCapture = null
    }
}

sealed interface VideoEvent {
    data object Started : VideoEvent
    data class Progress(val recordedDurationNanos: Long) : VideoEvent
    data class Saved(val file: File) : VideoEvent
    data class Failed(val cause: Throwable) : VideoEvent
}
