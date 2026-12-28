# BoardLens Recognition Lab

Standalone Android test bench for offline recognition of saved photos of physical chessboards. The production BoardLens repository is not modified.

## Active AI pipeline

Adapted from [Let-It-Chessify Android](https://github.com/shivanshbtr/Let-It-Chessify-apk) (MIT License):

1. **YOLOv8n-pose corner detector** — predicts the four board corners.
2. **YOLO piece detector** — finds piece bounding boxes.
3. **Physical CNN classifier** — classifies each detected piece as one of 12 chess-piece classes.
4. **Board mapping + FEN** — assigns detections to squares and generates piece-placement FEN.

The three ONNX files are downloaded at build time into app assets and run locally through ONNX Runtime Android. No cloud API, API key, or AI token is used. The APK is ARM64-only to reduce size.

## Scope and limitations

- This lab analyzes saved photos of physical boards. No screen capture, overlay, or live-game assistance.
- The corner model does not infer chess orientation. FEN assumes White is at the bottom; verify it manually.
- Accuracy and speed must be measured on the target phone with real sample photos.
- Side-to-move, en-passant, and move-history rights cannot be inferred from one still photo.

## Attribution

The Kotlin ONNX pipeline and models are adapted from shivanshbtr/Let-It-Chessify-apk, Copyright (c) 2026 Shivansh Batra, under the MIT License. See LICENSE-LET-IT-CHESSIFY. Upstream: https://github.com/shivanshbtr/Let-It-Chessify-apk

## Build

GitHub Actions downloads model assets during preBuild, builds the debug APK, and uploads it as boardlens-ai-recognition-lab-debug.