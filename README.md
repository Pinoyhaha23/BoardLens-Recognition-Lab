# BoardLens Recognition Lab

Standalone Android test bench for comparing chessboard recognition and calibration before integration into BoardLens. The production repository remains untouched.

## Planned engines
- 2D Chess OCR YOLO Medium (primary baseline)
- 2D Chess OCR YOLO Nano (lightweight baseline)
- ChessRec / ChessQueries Lite (research adapter)
- ChessQ V6 Nano (research adapter)

## Calibration tests
- Full-screenshot board localization
- Four-corner detection and manual correction
- Perspective rectification
- 64-square mapping and piece placement
- FEN validation and confidence reporting
- Recalibration after board movement

## Licensing
ChessRec / ChessQueries Lite and ChessQ V6 Nano are PolyForm Noncommercial. Keep them as optional research integrations unless permission or a compatible license is obtained. Verify exact model artifact licenses before redistribution. Do not bundle restricted model files in a distributable APK by default.

## Benchmark protocol
Run each engine on identical screenshots. Record board detection, corner error against manually marked ground truth, exact piece-placement accuracy, FEN validity, cold/warm latency, peak memory, and model size. Group results by board size, theme, orientation, scaling, and occlusion. Desktop GPU timing is not a substitute for actual Android measurements.

## Status
Initial Android shell only. Model inference, editable corner calibration, and device benchmarks are not implemented yet.