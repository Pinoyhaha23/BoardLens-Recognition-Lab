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

## Milestone 2.5 — Temporal CV experiment
- [ ] Select two saved images of the same physical board
- [ ] Rectify both images into a common 8×8 coordinate space
- [ ] Compare corresponding squares and report changed-square candidates
- [ ] Add confidence/quality checks for lighting and alignment
- [ ] Test against manually labeled image pairs
- [ ] Keep change detection separate from piece classification

## Milestone 3 — Recognition adapters
- [ ] ChessTal CNN (existing offline baseline; validate output and confidence)
- [ ] YOLO Medium ONNX adapter (only planned YOLO engine; weights and Android adapter not yet integrated)
- [x] ChessTal CNN ONNX model packaged for saved-image piece recognition

## Milestone 4 — Evaluation
- [ ] Shared screenshot and image-pair test set with manually labeled ground truth
- [ ] Per-square accuracy and exact-position score
- [ ] Board/corner detection score
- [ ] Changed-square precision/recall
- [ ] Device latency and memory measurements
- [ ] Exportable benchmark report

## Milestone 5 — Integration package
- [ ] Select winning compatible model and calibration pipeline
- [ ] Extract reusable recognition module
- [ ] Document API and integration steps for BoardLens
- [ ] No production integration until user approves results
