# Implementation roadmap

## Milestone 1 — Android shell
- [x] Independent Android application
- [x] Screenshot picker
- [x] CI debug APK workflow

## Milestone 2 — Calibration workbench
- [ ] Display selected screenshot at correct aspect ratio
- [ ] Four draggable corner handles
- [ ] Save and reload corner coordinates
- [ ] Perspective warp to an 8×8 canonical board
- [ ] Overlay 64 square boundaries for manual verification

## Milestone 3 — Recognition adapters
- [ ] YOLO Nano ONNX adapter
- [ ] YOLO Medium ONNX adapter
- [ ] ChessRec adapter (license-gated)
- [ ] ChessQ Nano adapter (license-gated)

## Milestone 4 — Evaluation
- [ ] Shared screenshot test set and manually labeled FEN ground truth
- [ ] Per-square accuracy and exact-position score
- [ ] Board/corner detection score
- [ ] Device latency and memory measurements
- [ ] Exportable benchmark report

## Milestone 5 — Integration package
- [ ] Select winning compatible model and calibration pipeline
- [ ] Extract reusable recognition module
- [ ] Document API and integration steps for BoardLens
- [ ] No production integration until user approves results
