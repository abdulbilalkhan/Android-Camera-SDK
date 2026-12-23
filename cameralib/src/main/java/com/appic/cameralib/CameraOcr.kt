package com.appic.cameralib

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

data class DocumentTextResult(
    val text: String,
    val panNumber: String?,
    val aadhaarNumber: String?,
    val dateOfBirth: String?,
    val drivingLicenceNumber: String?
)

/** On-device OCR. Recognized text is not uploaded by this library. */
object CameraOcr {
    fun recognize(
        context: Context,
        imageUri: Uri,
        onSuccess: (DocumentTextResult) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            recognizer.process(InputImage.fromFilePath(context, imageUri))
                .addOnSuccessListener { result -> onSuccess(DocumentNumberParser.parse(result.text)) }
                .addOnFailureListener { error -> onFailure(error) }
                .addOnCompleteListener { recognizer.close() }
        } catch (error: Exception) {
            recognizer.close()
            onFailure(error)
        }
    }
}

object DocumentNumberParser {
    private val pan = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val aadhaar = Regex("(?<![0-9])[2-9][0-9]{3}[ -]?[0-9]{4}[ -]?[0-9]{4}(?![0-9])")
    private val dob = Regex("\\b(?:0[1-9]|[12][0-9]|3[01])[-/](?:0[1-9]|1[0-2])[-/](?:19|20)[0-9]{2}\\b")
    private val licence = Regex("\\b[A-Z]{2}[- ]?[0-9]{2}[- ]?(?:19|20)[0-9]{2}[0-9]{7}\\b")

    fun parse(rawText: String): DocumentTextResult {
        val normalized = rawText.uppercase().replace(Regex("[ \\t]+"), " ").trim()
        return DocumentTextResult(
            text = rawText,
            panNumber = pan.find(normalized)?.value,
            aadhaarNumber = aadhaar.find(normalized)?.value?.replace(" ", "")?.replace("-", ""),
            dateOfBirth = dob.find(normalized)?.value,
            drivingLicenceNumber = licence.find(normalized)?.value?.replace(" ", "")?.replace("-", "")
        )
    }
}
