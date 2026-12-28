package com.boardlens.recognitionlab

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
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
        val i = Intent(this, ScreenShareService::class.java).apply { putExtra(ScreenShareService.EXTRA_CODE, code); putExtra(ScreenShareService.EXTRA_DATA, data) }
        ContextCompat.startForegroundService(this, i)
    }
}

@Composable
private fun LabHome() {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("Screen sharing is off.") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri = it }
    val share = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            if (!Settings.canDrawOverlays(activity)) {
                status = "Allow display over other apps, then tap Share Screen again."
                activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}")))
            } else { activity.startShare(result.resultCode, data); status = "Starting. Look for the floating lab panel." }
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
                Text("Android asks for screen-sharing consent. The floating panel includes a visual 8×8 alignment grid and Stop control.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Screenshot input", style = MaterialTheme.typography.titleMedium)
                Text(imageUri?.toString() ?: "No screenshot selected")
                Button(onClick = { picker.launch("image/*") }) { Text("Choose screenshot") }
            }
        }
        Text("Recognition engines", style = MaterialTheme.typography.titleLarge)
        EngineCard("2D Chess OCR · YOLO Medium", "Primary baseline · ONNX · approx. 81.8 MB")
        EngineCard("2D Chess OCR · YOLO Nano", "Lightweight comparison · ONNX · approx. 9.82 MB")
        EngineCard("ChessRec · ChessQueries Lite", "Research adapter · noncommercial license")
        EngineCard("ChessQ V6 Nano", "Research adapter · noncommercial license")
        Text("Calibration suite", style = MaterialTheme.typography.titleLarge)
        EngineCard("Board localization", "Find board bounds in a full screenshot.")
        EngineCard("Four-corner calibration", "Estimate four corners and measure error.")
        EngineCard("Perspective correction", "Rectify skewed boards before square classification.")
        EngineCard("Square mapping + FEN", "Map 64 squares, validate positions, and report confidence.")
        Text("The live overlay is currently a visual alignment aid. Automatic board detection and model inference are not implemented yet.", style = MaterialTheme.typography.bodySmall)
    }
}
@Composable
private fun EngineCard(title: String, detail: String) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall) } }
}
