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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { LabHome() } } }
    fun startShare(code: Int, data: Intent) {
        val i = Intent(this, ScreenShareService::class.java).apply {
            putExtra(ScreenShareService.EXTRA_CODE, code)
            putExtra(ScreenShareService.EXTRA_DATA, data)
        }
        ContextCompat.startForegroundService(this, i)
    }
}

@Composable
private fun LabHome() {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("Screen sharing is off.") }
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
            } else {
                activity.startShare(result.resultCode, data)
                status = "Starting screen share. Board localization uses OpenCV; YOLO Medium is not connected yet."
            }
        } else status = "Screen sharing was cancelled."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("BoardLens Recognition Lab", style = MaterialTheme.typography.headlineSmall)
        Text("Independent test environment. BoardLens main is not modified.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Board localization", style = MaterialTheme.typography.titleMedium)
                Text("YOLO Medium is the only planned detector. Its model weights and Android inference adapter are not in this repository yet, so the current corner/grid detector is still OpenCV.", style = MaterialTheme.typography.bodySmall)
                Text(status, style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    val manager = activity.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    share.launch(manager.createScreenCaptureIntent())
                }) { Text("Share Screen · board detection test") }
                Text("Screen sharing is for checking board localization only. Piece recognition is available below for saved screenshots.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Piece recognition · ChessTal CNN", style = MaterialTheme.typography.titleMedium)
                Text("Offline model: 12 piece classes plus empty square. Runs locally on the phone and returns a piece-placement FEN.", style = MaterialTheme.typography.bodySmall)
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
                }) { Text(if (scanning) "Analyzing…" else "Recognize pieces offline") }
                Text(scanResult, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Recognition pipeline", style = MaterialTheme.typography.titleLarge)
        EngineCard("1 · Board localization", "Current implementation: OpenCV corner detection. YOLO Medium is the target replacement once its ONNX weights are integrated.")
        EngineCard("2 · Perspective correction", "Warp the detected four corners into a square 8×8 board.")
        EngineCard("3 · Piece classification", "ChessTal CNN classifies each square into one of 12 pieces or empty.")
        EngineCard("4 · FEN output", "Create the piece-placement field. Side to move and castling rights cannot be inferred from a still image.")
    }
}
@Composable
private fun EngineCard(title: String, detail: String) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall) } }
}
