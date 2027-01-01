# SHARP SCAN

Brand-new native Android Camera2 application (`com.sharpscan.camera`) designed for **Walton NEXG N28 (Android 16)** with a monochrome Liquid Glass interface inspired by flagship computational photography systems.

## Bundled Offline AI Models (No Internet Required)
All models are bundled directly inside `app/src/main/assets/models/` (uncompressed via `androidResources.noCompress`) and verified with SHA-256 checksums in **Settings → Diagnostics & Offline AI**:
- `selfie_multiclass_256x256.tflite` (~16 MB) — 6-class full-body segmentation (Background, Hair, Body Skin including arms/hands/fingers/legs/feet, Face Skin, Clothes, Accessories/Shoes).
- `hair_segmenter.tflite` (~764 KB) — Fine hair-edge refinement pass during high-quality portrait capture.
- `selfie_segmenter.tflite` (~244 KB) — Fast low-latency live preview fallback.
- `com.google.mlkit:barcode-scanning:17.3.0` — Bundled offline QR & barcode scanner (zero Play Services download).

## Core Architecture
- `hardware/DeviceCompatibilityAuditor.kt` — Real Camera2, `CamcorderProfile`, `MediaCodecList`, and `SensorManager` hardware audit. Hides `0.6x` unless a true ultrawide lens exists; never silently downgrades unsupported video profiles.
- `hardware/MotionStabilizerEngine.kt` — Honest lightweight gyroscope/accelerometer software stabilization (`OFF`, `LIGHT` [default], `STANDARD`). Reports `Active`, `Partially Active`, or `Unavailable` — never claims hardware OIS/EIS.
- `hardware/CameraSessionController.kt` — Center-crop `TextureView` transform (zero aspect-ratio stretching), independent Photo vs Video EV/WB/Focus/Zoom, Tap-to-Focus, long-press AE/AF Lock, RAW DNG (if supported), Pause/Resume & still snapshots during video recording.
- `ai/PortraitSegmentationPipeline.kt` — 10-stage full-body foreground protection pipeline with conservative uncertainty lifting, extremity safety dilation, joint bilateral edge refinement, temporal EMA smoothing, and internal **Mask Diagnostic View** (`OFF` / `MASK` / `CLASSES`).
- `ai/BokehOpticalRenderer.kt` — 11 genuinely distinct bokeh algorithms (`Natural`, `Biotar-inspired Swirl`, `Planar-inspired`, `Sonnar-inspired`, `Distagon-inspired`, `Cinematic Oval`, `Creamy`, `Soft Circular`, `Dreamy Glow`, `Vintage Portrait`, `Classic Portrait`), computational aperture `f/0.95`–`f/16`, and non-whitening skin/beauty controls.
- `ai/ComputationalPhotoPipeline.kt` — Multi-frame Night/Long Exposure stacking, Document Scanner contrast enhancement, Food micro-contrast, Super Moon highlight guard, Panorama stitcher, and H.264 Time-Lapse MP4 encoder.

## Physical Device Test Checklist (Walton NEXG N28 — Android 16)
1. **Offline Test**: Enable Airplane Mode (Wi-Fi & mobile data OFF), open **Portrait**, confirm all bundled models load in **Diagnostics & Offline AI** without network access.
2. **Portrait Full-Body & Mask Audit**: Enable `FOCUS → MASK VIEW → CLASSES` and verify standing, sitting, raised hands, loose hair, patterned clothing, shoes, and two people together keep hands/fingers/feet/hair/clothes cyan/sharp.
3. **Bokeh Styles**: Capture identical scenes with `Natural`, `Biotar-inspired Swirl`, `Cinematic Oval`, and `Dreamy Glow` at `f/1.4` and `f/5.6`. Confirm preview blur matches saved image.
4. **Smooth Zoom Wheel**: Drag slowly and quickly from `1x → 2x → 3x → 5x → 10x → 20x` and pinch-to-zoom; confirm no jumps or black frames. Verify `DIGITAL CROP` / `DIGITAL SUPER ZOOM` labels appear honestly.
5. **Aspect Ratios**: Switch `4:3`, `16:9`, `1:1`, `9:16`, `FULL` and verify zero stretching in preview and saved MediaStore photos.
6. **Video & Stabilization**: Check **Diagnostics & Offline AI** for which profiles (`720p30`, `720p60`, `1080p30`, `1080p60`, `2K30`) are genuinely supported. Test `OFF`, `LIGHT`, and `STANDARD`, Pause/Resume, and still snapshot while recording.
7. **Low-Light Comparison**: Record 10s each at `720p30` and `1080p30` in low light and confirm exposure consistency.
8. **Gallery & Restart**: Verify photos/videos appear in the phone's system Gallery, restart Sharp Scan, and confirm settings persist.
