# Upstream CV review: chessAutomation_CV

Source: https://github.com/simarmehta/chessAutomation_CV

## What the project actually does

The repository is a Python/OpenCV research prototype for physical-board images and video. Its pipeline:

1. Finds chessboard geometry from saddle points, contours, and an estimated grid.
2. Warps the board into a normalized view.
3. Computes gradient-magnitude images for two board observations.
4. Aligns the second observation to the first using internal grid points and a homography.
5. Subtracts the aligned images, scores changed squares, and guesses the two squares involved in a move.

The important distinction: this is primarily **board geometry plus temporal change/move detection**. The inspected `helper.py` does not expose a trained piece classifier or a per-square mapping to the 12 chess piece classes. The `nextMove` routine infers a source and destination square from two observations; it does not independently recognize every piece.

## Portability and risks

- The implementation is Python and depends on a large scientific/visualization stack in addition to OpenCV and NumPy.
- The Flask app contains a developer-specific Windows image directory, so it is not a reusable Android app.
- The repository has no declared license in its GitHub metadata. Do not copy or redistribute its source code/assets into BoardLens until the author/license status is clarified.
- The algorithm assumes two observations of the same physical board and attempts to align them. It may be sensitive to lighting changes, shadows, hand occlusion, camera movement, and piece motion between frames.
- The README's real-time claim should be treated as a project description, not a verified Android performance result.

## BoardLens adaptation plan

Implement an original Kotlin/OpenCV experiment rather than copying the upstream Python code:

1. Accept two user-selected saved images of the same physical board.
2. Detect and rectify the board independently in each image using the lab's existing board detector.
3. Compare corresponding squares after normalization and report changed-square candidates.
4. Keep the result as changed-square evidence only; do not claim piece identities or a legal move unless a separate recognizer and validation step supports that result.
5. Benchmark on manually labeled image pairs, including camera movement, lighting changes, and occlusion.

ChessTal remains the piece-classification baseline. The CV change detector is a complementary experiment, not a replacement for a piece recognizer.
