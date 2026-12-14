# Architecture & Implementation Documentation

This document explains the architecture, directory structure, and responsibilities of every file in the **Android Computer Vision Backend** (`com.example.cvbackend`).

---

## 1. High-Level Architecture

The module is a pure **Android library (`com.android.library`)** implementing an on-device computer vision processing layer in **Kotlin** using the **official OpenCV Android SDK (`org.opencv:opencv:4.10.0`)** and **Kotlin Coroutines**. It contains **no UI** (no Activities, XML layouts, or Jetpack Compose screens).

### Core Design Principles

1. **Off-Main-Thread Execution**:
   - OpenCV native initialization runs on `Dispatchers.IO`.
   - All image processing pipelines run on `Dispatchers.Default` via `DispatcherProvider`.
2. **Deterministic Native Memory Management**:
   - OpenCV `Mat`, `MatOfPoint`, `MatOfPoint2f`, `MatOfRect`, and `MatOfByte` objects wrap C++ heap allocations.
   - Intermediate matrices are scoped with `Mat.use { ... }` (`try/finally { release() }`) or `releaseAll()` so native memory is freed even when exceptions occur.
3. **Fail-Fast Input & Config Validation**:
   - Inputs (`Bitmap`, `Mat`, `ByteArray`) and stage configurations are validated before native OpenCV calls execute.
4. **Structured Results & Error Handling**:
   - Public service methods return `CvResult<T>` (`CvResult.Success` with `ProcessingMetadata`, or `CvResult.Error` with `CvErrorCode`, stage name, message, and cause).
   - Coroutine `CancellationException` is always rethrown to preserve structured concurrency.
5. **Testability**:
   - `OpenCvLoaderAdapter`, `DispatcherProvider`, and `CvLogger` are interfaces/abstractions, allowing fast JVM unit tests without native `.so` binaries alongside on-device `androidTest` suites.

### Processing Pipeline Flow

```text
Input Bitmap
   │
   ▼
OpenCvManager.ensureInitialized() + ImageValidator.validateBitmap()
   │
   ▼
BitmapMatConverter.bitmapToMat()  ──► RGBA Mat
   │
   ├─► [1] ImagePreprocessor        (resize, color space, denoise, normalize)
   ├─► [2] ImageFilterProcessor     (blur, bilateral, CLAHE, equalize, sharpen, morphology)
   ├─► [3] EdgeAndContourAnalyzer   (Canny edges + contour metrics)
   │        └─► ShapeDetector       (geometric shape classification)
   ├─► [4] ImageSegmenter           (thresholding, morphology cleanup, connected components)
   │
   ▼
BitmapMatConverter.matToBitmap()  ──► CvResult.Success<PipelineResponse> + ProcessingMetadata
```

---

## 2. Directory Structure

```text
.
├── build.gradle.kts                 # Root Gradle build script (AGP 8.5.2, Kotlin 1.9.24)
├── settings.gradle.kts              # Repository & module configuration (:app)
├── gradle.properties                # JVM & AndroidX Gradle properties
├── local.properties                 # Local Android SDK path (gitignored)
├── gradlew / gradlew.bat            # Gradle 8.7 Wrapper scripts
├── gradle/wrapper/                  # Gradle Wrapper JAR & properties
├── README.md                        # Quickstart & setup guide
├── documentation.md                 # This architecture & file reference
├── contributing.md                  # Contributor guidelines & workflow
└── app/
    ├── build.gradle.kts             # Android library module config & dependencies
    ├── proguard-rules.pro           # ProGuard keep rules for org.opencv.**
    ├── consumer-rules.pro           # Consumer ProGuard rules for library users
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml  # Minimal library manifest
        │   └── java/com/example/cvbackend/
        │       ├── core/            # Error codes, exceptions, logging, dispatchers
        │       ├── opencv/          # OpenCV initialization & lifecycle management
        │       ├── models/          # Result wrappers, configs, and output models
        │       ├── utils/           # Bitmap/Mat conversion, validation, Mat cleanup
        │       ├── preprocessing/   # Image preprocessing & filtering processors
        │       ├── detection/       # Edge/contour analysis, shape & object detection
        │       ├── segmentation/    # Thresholding & connected-component segmentation
        │       └── processing/      # Unified coroutine ImageProcessingService
        ├── test/java/com/example/cvbackend/
        │   ├── detection/           # Shape classification unit tests
        │   ├── models/              # Config validation unit tests
        │   ├── opencv/              # OpenCvManager lifecycle unit tests
        │   ├── processing/          # ImageProcessingService unit tests
        │   └── utils/               # ImageValidator unit tests
        └── androidTest/java/com/example/cvbackend/
            └── OpenCvProcessingInstrumentedTest.kt  # On-device native OpenCV test
```

---

## 3. File-by-File Reference

### `core/` — Cross-Cutting Infrastructure
- **`CvErrorCode.kt`**: Enumerates standardized error codes (`OPENCV_NOT_INITIALIZED`, `OPENCV_INIT_FAILED`, `INVALID_IMAGE_INPUT`, `INVALID_CONFIGURATION`, `UNSUPPORTED_COLOR_SPACE`, `PROCESSING_FAILED`, `OPERATION_CANCELLED`, `RESOURCE_DISPOSED`).
- **`CvException.kt`**: Defines `CvException` and domain-specific subclasses (`OpenCvInitializationException`, `InvalidImageInputException`, `InvalidConfigurationException`, `ImageProcessingException`) carrying `errorCode` and optional `stage`.
- **`CvLogger.kt`**: Defines the `CvLogger` interface, `CvLogLevel` enum, `LogcatCvLogger` (Android `android.util.Log` implementation), and `NoOpCvLogger` (for tests/silent builds).
- **`DispatcherProvider.kt`**: Defines `DispatcherProvider` (`main`, `default`, `io`) and `DefaultDispatcherProvider` so background execution is injectable and deterministic in unit tests.

### `opencv/` — Native Runtime & Lifecycle
- **`OpenCvState.kt`**: Sealed class representing OpenCV initialization state (`Uninitialized`, `Initializing`, `Initialized(version)`, `Failed(error)`).
- **`OpenCvManager.kt`**: Thread-safe (`Mutex`) singleton/injectable manager that initializes OpenCV via `OpenCVLoader.initLocal()` on `Dispatchers.IO`, exposes `StateFlow<OpenCvState>`, provides `ensureInitialized()`, and implements `DefaultLifecycleObserver` (`onDestroy` resets manager state). Uses `OpenCvLoaderAdapter` so lifecycle logic is unit-testable without native `.so` binaries.

### `models/` — Configurations, Requests & Results
- **`CvResult.kt`**: Defines `CvResult.Success<T>`, `CvResult.Error`, `ProcessingMetadata` (duration, input/output dimensions, applied stages), and functional helpers (`getOrNull`, `getOrThrow`, `map`, `onSuccess`, `onError`, `fromThrowable`).
- **`PreprocessingConfig.kt`**: Defines `ColorSpace` (`RGBA`, `RGB`, `BGR`, `GRAY`) and `PreprocessingConfig` (target dimensions, aspect ratio preservation, normalization, `CV_32F` float output, Gaussian denoise kernel) with `validate()`.
- **`FilterConfig.kt`**: Defines `MorphologyType` and sealed `FilterOperation` variants (`GaussianBlur`, `MedianBlur`, `BilateralFilter`, `Clahe`, `HistogramEqualization`, `Sharpen`, `BrightnessContrast`, `Morphology`), each with `validate()`.
- **`DetectionModels.kt`**: Defines `BoundingBox`, `ContourInfo`, `EdgeDetectionConfig`, `ShapeType`, `DetectedShape`, `DetectedObject`, and `CascadeDetectionConfig`.
- **`SegmentationModels.kt`**: Defines `ThresholdMethod` (`BINARY`, `BINARY_INV`, `OTSU`, `ADAPTIVE_MEAN`, `ADAPTIVE_GAUSSIAN`), `SegmentationConfig`, `SegmentationRegion`, and `SegmentationResult`.
- **`PipelineModels.kt`**: Defines `PipelineRequest` and `PipelineResponse` (processed/edge bitmaps, contours, shapes, segmentation result, and per-stage timings).

### `utils/` — Memory Safety, Validation & Conversions
- **`MatExtensions.kt`**: Provides `inline fun <M : Mat, T> M.use(block: (M) -> T): T` for automatic `Mat.release()`, `Iterable<Mat>.releaseAll()`, `Mat?.isValid()`, and `Mat?.requireValid()`.
- **`BitmapMatConverter.kt`**: Converts safely between Android `Bitmap` (`ARGB_8888`, `RGB_565`, or copied software bitmaps) and OpenCV `Mat` (`bitmapToMat`, `matToBitmap`), plus `decodeBytesToMat` for encoded `ByteArray`s.
- **`ImageValidator.kt`**: Validates `Bitmap` (non-null, not recycled, positive dimensions, max dimension `8192`, max pixel count `8192 * 4096`), `Mat`, and `ByteArray` inputs.

### `preprocessing/` — Preprocessing & Image Enhancement
- **`ImagePreprocessor.kt`**: Executes resizing (`INTER_AREA` for downscaling, `INTER_LINEAR` for upscaling), color-space conversions, optional Gaussian denoising, and min-max normalization / `CV_32F` conversion.
- **`ImageFilterProcessor.kt`**: Executes sequential `FilterOperation`s. Handles OpenCV channel constraints transparently (e.g., converting 4-channel `RGBA` to `RGB` for `bilateralFilter`, and applying `CLAHE`/`equalizeHist` on the `L` channel in `Lab` space for color images).

### `detection/` — Edge, Contour, Shape & Object Detection
- **`EdgeAndContourAnalyzer.kt`**: Runs Canny edge detection (`Imgproc.Canny`) and extracts external contours (`Imgproc.findContours` + `approxPolyDP`), computing area, perimeter, bounding box, circularity, aspect ratio, and vertex count. Returns `EdgeAnalysisOutput` (`AutoCloseable`).
- **`ShapeDetector.kt`**: Classifies `ContourInfo` descriptors into `ShapeType` (`TRIANGLE`, `SQUARE`, `RECTANGLE`, `PENTAGON`, `HEXAGON`, `CIRCLE`, `POLYGON`, `UNKNOWN`) with heuristic confidence scores.
- **`ObjectDetector.kt`**: Provides local Haar/LBP `CascadeClassifier` detection (`detectWithCascade`) and normalized cross-correlation template matching (`detectByTemplate`).

### `segmentation/` — Foreground Segmentation
- **`ImageSegmenter.kt`**: Applies binary, Otsu, or adaptive thresholding, optional morphological open/close cleanup, and `Imgproc.connectedComponentsWithStats` to produce `SegmentationOutput` (`maskMat`, `SegmentationRegion` list, and `foregroundRatio`).

### `processing/` — Unified Service Facade
- **`ImageProcessingService.kt`**: High-level coroutine service coordinating `OpenCvManager`, input/config validation, and all processing stages (`processPipeline`, `preprocess`, `applyFilters`, `detectEdgesAndContours`, `detectShapes`, `segmentImage`, `detectObjectsWithCascade`), returning `CvResult<T>` with stage timings.

### `test/` & `androidTest/` — Verification
- **`OpenCvManagerTest.kt`**: Verifies initialization, idempotent version caching, failure state on `initLocal() == false`, `ensureInitialized()` guard, and `release()`.
- **`ConfigValidationTest.kt`**: Verifies valid and invalid parameter checks across all config classes.
- **`ShapeDetectorTest.kt`**: Verifies geometric shape classification rules.
- **`ImageValidatorTest.kt`**: Verifies null, recycled, zero-dimension, and oversized `Bitmap` / empty `ByteArray` rejections.
- **`ImageProcessingServiceTest.kt`**: Verifies uninitialized OpenCV error handling and invalid input propagation on `TestDispatcher`.
- **`OpenCvProcessingInstrumentedTest.kt`**: On-device test verifying real OpenCV native library loading and end-to-end square detection + Otsu segmentation on a synthetic `Bitmap`.
