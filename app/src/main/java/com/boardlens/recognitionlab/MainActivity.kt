package com.boardlens.recognitionlab

import android.net.Uri
import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LabHome() } }
    }
}

@Composable
private fun LabHome() {
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf("Choose a chess screenshot to start.") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        imageUri = uri
        message = if (uri == null) "No image selected." else "Screenshot loaded. Calibration tools are the next milestone."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("BoardLens Recognition Lab", style = MaterialTheme.typography.headlineSmall)
        Text("Independent test environment. BoardLens main is not modified.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Screenshot input", style = MaterialTheme.typography.titleMedium)
                Text(imageUri?.toString() ?: "No screenshot selected")
                Button(onClick = { picker.launch("image/*") }) { Text("Choose screenshot") }
                Text(message, style = MaterialTheme.typography.bodySmall)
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
        Text("This is the initial app shell. Model inference, editable corner calibration, and phone benchmarks are not implemented yet.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EngineCard(title: String, detail: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}
