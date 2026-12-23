# CameraLib

Reusable Kotlin Android camera and document-capture library. This branch migrates the original Java application project to an Android Library (AAR).

## Stack
- Android Gradle Plugin 8.13.2, Gradle 8.13, Kotlin 2.2.21
- Compile SDK 36; minimum SDK 23
- CameraX 1.6.2 stable
- ML Kit on-device Text Recognition
- Scoped Storage / MediaStore; no broad media permission declarations

## Features implemented
- Lifecycle-bound CameraX preview and still capture
- Front/back lens selection, torch, zoom and tap-to-focus
- Silent video capture with quality fallback
- URI image decode, EXIF orientation, bounded resize and JPEG/Base64 encoding
- Shared gallery save using MediaStore; private app-specific image files
- On-device OCR with PAN/Aadhaar-like/DOB/driving-licence pattern extraction

## Add the module
~~~kotlin
dependencies {
    implementation(project(":cameralib"))
}
~~~

## Camera integration
The consuming app owns a PreviewView and requests CAMERA permission at runtime using the Activity Result API. Example:

~~~kotlin
val camera = CameraController(this)
camera.bindToLifecycle(
    owner = this,
    previewView = findViewById(R.id.previewView),
    onBound = { boundCamera -> /* ready */ },
    onError = { error -> /* report */ }
)
~~~

Capture:

~~~kotlin
val output = CameraMediaStore.appSpecificImageFile(this, "kyc-front")
camera.takePhoto(output, onSaved = { file -> /* process file */ }, onError = { /* handle */ })
~~~

Use setZoomRatio(2f), setTorch(true), focusAt(previewView, x, y), startVideo(file) and stopVideo() as required. Call release() when the screen is permanently disposed.

## Gallery selection
Use androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia for a single image or PickMultipleVisualMedia for multiple images. The system Photo Picker grants access only to selected media and avoids READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE / MANAGE_EXTERNAL_STORAGE. Persist a URI grant only when longer-term access is required.

## Storage and permissions
- Declare and request CAMERA at runtime in the host app.
- Video is silent by default; no microphone permission is required.
- Use Photo Picker for gallery selection; no broad storage permission is required.
- Use CameraMediaStore.saveImage for shared gallery output on Android 10+.
- Use appSpecificImageFile for private app-owned capture files.
- Do not add WRITE_EXTERNAL_STORAGE, READ_EXTERNAL_STORAGE, MANAGE_EXTERNAL_STORAGE or SYSTEM_ALERT_WINDOW for this library.
- Apps that build their own media browser must implement Android 14+ selected-photos access and the applicable media permissions.

## OCR and privacy
CameraOcr.recognize(context, uri, onSuccess, onFailure) performs on-device recognition. Pattern matches are extraction hints, not identity verification. Validate documents through an appropriate trusted service. Do not log OCR text, document numbers, image bytes or Base64 payloads.

## Migration notes
The old Java application sources remain in the repository as legacy reference but are no longer included in the Gradle build. The reusable module is :cameralib. Existing consumers must migrate to the new Kotlin API. No FileProvider authority is hard-coded or exported.

## Validation
Run ./gradlew :cameralib:testDebugUnitTest :cameralib:assembleRelease with JDK 17 and Android SDK 36 before merging. This branch has not yet been built on a physical device. Add publication coordinates and a license before distributing the AAR.
