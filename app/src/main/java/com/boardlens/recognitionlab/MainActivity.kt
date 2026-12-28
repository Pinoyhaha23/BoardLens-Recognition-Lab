package com.boardlens.recognitionlab

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { RecognitionLabScreen() } }
    }
}

@Composable
private fun RecognitionLabScreen() {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<PhysicalChessRecognizer.Result?>(null) }
    var status by remember { mutableStateOf("Choose a photo of a physical chessboard to begin.") }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        result = null
        if (uri != null) {
            scope.launch {
                status = "Loading photo…"
                bitmap = withContext(Dispatchers.IO) { decodeScaled(context, uri) }
                status = if (bitmap != null) "Photo ready. Run offline AI recognition." else "Could not open that image."
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("BoardLens Recognition Lab", style = MaterialTheme.typography.headlineSmall)
        Text("Offline AI · physical chessboard photos", style = MaterialTheme.typography.titleMedium)
        Text("YOLO board-corner detection + YOLO piece detection + CNN piece classification. Saved photos only; no screen sharing or live-game overlay.")

        Button(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Text("Choose chessboard photo")
        }
        Text(status, style = MaterialTheme.typography.bodySmall)

        bitmap?.let { image ->
            Text("Selected photo", style = MaterialTheme.typography.titleMedium)
            Image(
                image.asImageBitmap(),
                contentDescription = "Selected chessboard photo",
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)
            )
            Button(
                enabled = !running,
                onClick = {
                    running = true
                    result = null
                    status = "Running the three offline AI models…"
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                check(OpenCVLoader.initLocal()) { "OpenCV could not initialize." }
                                PhysicalChessRecognizer(context).scan(image)
                            }
                        }
                        outcome.onSuccess {
                            result = it
                            status = "Recognition complete · ${it.detectedPieces} piece boxes · ${it.classifiedPieces} classified"
                        }.onFailure {
                            status = "Recognition failed: ${it.message ?: "unknown error"}"
                        }
                        running = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (running) "Recognizing…" else "Run AI recognition")
            }
        }

        result?.let { data ->
            HorizontalDivider()
            Text("AI detection preview", style = MaterialTheme.typography.titleLarge)
            Image(
                data.preview.asImageBitmap(),
                contentDescription = "AI board and piece detections",
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
            )
            Text("Board corner confidence: ${(data.boardConfidence * 100).toInt()}%")
            Text("Detected: ${data.detectedPieces} · Classified: ${data.classifiedPieces}")
            Text("Piece-placement FEN", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(data.fen) }
            Text("Recognized pieces", style = MaterialTheme.typography.titleMedium)
            if (data.details.isEmpty()) Text("No pieces were assigned to squares.")
            else data.details.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (data.warnings.isNotEmpty()) {
                Text("Please verify", style = MaterialTheme.typography.titleMedium)
                data.warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            Text(
                "FEN assumes White is at the bottom. Confirm board orientation and piece labels before using it.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Text("Models run locally with ONNX Runtime. No cloud API, API key, or AI tokens.", style = MaterialTheme.typography.bodySmall)
        Text("Adapted from Let-It-Chessify Android under the MIT License.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun decodeScaled(context: android.content.Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1800) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}
