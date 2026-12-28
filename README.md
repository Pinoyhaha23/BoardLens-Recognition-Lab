# BoardLens Recognition Lab

Standalone Android test bench for comparing chessboard geometry, offline piece recognition, and calibration before integration into BoardLens. The production repository remains untouched.

## Current implementation
- OpenCV board-boundary detection with a checkerboard-pattern fallback (used by the screen-share visualization).
- ChessTal CNN piece recognition for saved screenshots, with 13 classes (12 pieces plus empty) and piece-placement FEN output.
- The ChessTal ONNX weights are downloaded from the MIT-licensed Hugging Face model repository during the Android build and packaged into the APK assets.
- The screen-share overlay is board-localization only; it does not run piece recognition.
- YOLO Medium is the only planned YOLO detector. Its ONNX weights and Android inference adapter are not yet present, so it is **not currently running**. The other YOLO/ChessRec/ChessQ selectors have been removed.

## Calibration tests
- Full-image board localization
- Four-corner detection and manual correction
- Perspective rectification
- 64-square mapping and piece placement
- FEN validation and confidence reporting
- Recalibration after board movement

## Licensing
ChessRec / ChessQueries Lite and ChessQ V6 Nano are PolyForm Noncommercial. Keep them as optional research integrations unless permission or a compatible license is obtained. Verify exact model artifact licenses before redistribution. Do not bundle restricted model files in a distributable APK by default.

The upstream `simarmehta/chessAutomation_CV` repository has no declared license in its GitHub metadata. Do not copy its source or assets into this repository unless its licensing status is clarified. BoardLens experiments should be independently implemented.

## Benchmark protocol
Run each compatible engine on identical saved screenshots. Record board detection, corner error against manually marked ground truth, exact piece-placement accuracy, FEN validity, cold/warm latency, peak memory, and model size. For temporal CV, also record changed-square precision/recall under camera movement, lighting changes, and occlusion. Desktop GPU timing is not a substitute for actual Android measurements.

## Status
The Android shell, OpenCV board detector, and saved-image ChessTal piece recognizer are present. YOLO Medium integration, temporal image-pair comparison, editable corner calibration, and device benchmarks remain to be implemented.
