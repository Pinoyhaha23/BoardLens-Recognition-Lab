# BoardLens Recognition Lab

Standalone Android test bench for comparing chessboard geometry, offline piece recognition, and calibration before integration into BoardLens. The production repository remains untouched.

## Current implementation
- OpenCV board-boundary detection with a checkerboard-pattern fallback.
- Perspective rectification and 64-square input preparation.
- ChessTal ONNX CNN for offline piece-placement recognition from a saved image.
- FEN piece-placement output and average classifier confidence.
- Android screenshot picker and experimental screen-capture board-detection overlay.

## Experimental directions
- **Temporal OpenCV change detection:** compare two saved images of the same physical board and identify changed-square candidates. This is not a piece classifier.
- **YOLO Nano / Medium:** planned ONNX recognition adapters.
- **ChessRec / ChessQ:** research adapters only; review license terms before redistribution.

## Review of chessAutomation_CV
The upstream Python project detects board geometry, aligns two observations, and infers likely changed squares from image differences. The inspected implementation does not provide a trained 12-piece classifier. See [the technical review](docs/CHESSAUTOMATION_CV_REVIEW.md) before adapting the idea.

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
The Android shell, board detector, and ChessTal offline recognizer are present. The temporal image-pair experiment, editable corner calibration, additional model adapters, and device benchmarks remain to be implemented.
