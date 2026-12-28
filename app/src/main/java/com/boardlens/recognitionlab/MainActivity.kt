package com.boardlens.recognitionlab

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private data class RecognitionEngine(val id: String, val title: String, val detail: String)
private val engines = listOf(
    RecognitionEngine("yolo_medium", "2D Chess OCR · YOLO Medium", "Primary baseline · ONNX · approx. 81.8 MB"),
    RecognitionEngine("yolo_nano", "2D Chess OCR · YOLO Nano", "Lightweight baseline · ONNX · approx. 9.82 MB"),
    RecognitionEngine("chessrec", "ChessRec · ChessQueries Lite", "Research adapter · noncommercial license"),
    RecognitionEngine("chessq_nano", "ChessQ V6 Nano", "Research adapter · noncommercial license")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { LabHome() } } }
    fun startShare(code: Int, data: Intent, engineId: String) {
        val i = Intent(this, ScreenShareService::class.java).apply {
            putExtra(ScreenShareService.EXTRA_CODE, code)
            putExtra(ScreenShareService.EXTRA_DATA, data)
            putExtra(ScreenShareService.EXTRA_ENGINE, engineId)
        }
        ContextCompat.startForegroundService(this, i)
    }
}

@Composable
private fun LabHome() {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("Screen sharing is off.") }
    var selectedEngine by remember { mutableStateOf(engines.first().id) }
    var scanResult by remember { mutableStateOf("Choose a saved screenshot, then analyze it offline.") }
    var scanning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri = it }
    val share = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            if (!Settings.canDrawOverlays(activity)) {
                status = "Allow display over other apps, then tap Share Screen again."
                activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}")))
            } else { activity.startShare(result.resultCode, data, selectedEngine); status = "Starting screen share with ${engines.first { it.id == selectedEngine }.title} selected." }
        } else status = "Screen sharing was cancelled."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("BoardLens Recognition Lab", style = MaterialTheme.typography.headlineSmall)
        Text("Independent test environment. BoardLens main is not modified.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Live screen test", style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    val manager = activity.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    share.launch(manager.createScreenCaptureIntent())
                }) { Text("Share Screen") }
                Text("Android asks for screen-sharing consent. The floating panel lets you change the selected engine while sharing.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recognition engine · test one at a time", style = MaterialTheme.typography.titleMedium)
                engines.forEach { engine ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        RadioButton(selected = selectedEngine == engine.id, onClick = { selectedEngine = engine.id })
                        Column(Modifier.weight(1f).padding(top = 8.dp)) {
                            Text(engine.title, style = MaterialTheme.typography.bodyLarge)
                            Text(engine.detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("Engine selection is wired into the lab controls. Model inference adapters are still pending, so selecting an engine does not yet produce recognition results.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Screenshot input", style = MaterialTheme.typography.titleMedium)
                Text(imageUri?.toString() ?: "No screenshot selected")
                Button(onClick = { picker.launch("image/*") }) { Text("Choose saved screenshot") }
                Button(enabled = imageUri != null && !scanning, onClick = {
                    val uri = imageUri ?: return@Button
                    scanning = true
                    scanResult = "Analyzing image on this device…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val bitmap = activity.contentResolver.openInputStream(uri).use { stream ->
                                    requireNotNull(stream) { "Could not open selected image." }.let { BitmapFactory.decodeStream(it) }
                                } ?: error("Image could not be decoded.")
                                ChessTalRecognizer(activity).scan(bitmap)
                            }.getOrElse { "Recognition failed: " + (it.message ?: "unknown error") }
                        }
                        scanResult = result
                        scanning = false
                    }
                }) { Text(if (scanning) "Analyzing…" else "Analyze saved position offline") }
                Text(scanResult, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Calibration suite", style = MaterialTheme.typography.titleLarge)
        Text("Saved-image recognition runs locally on your phone. It detects the board, classifies 64 squares, and creates a piece-placement FEN. Turn and castling rights are not inferred from a still image.", style = MaterialTheme.typography.bodySmall)
        EngineCard("Board localization", "Find board bounds in a full screenshot.")
        EngineCard("Four-corner calibration", "Estimate four corners and measure error.")
        EngineCard("Perspective correction", "Rectify skewed boards before square classification.")
        EngineCard("Square mapping + FEN", "Map 64 squares, validate positions, and report confidence.")
        Text("Offline screenshot recognition uses the ChessTal CNN model. The separate screen-sharing experiment remains board-localization only; it does not run piece inference.", style = MaterialTheme.typography.bodySmall)
    }
}
@Composable
private fun EngineCard(title: String, detail: String) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall) } }
}
