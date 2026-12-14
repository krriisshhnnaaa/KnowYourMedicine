# KnowYourMedicine

A Kotlin Android project using the **OpenCV Android SDK** for on-device computer vision processing.

## Computer Vision Backend Architecture

The `app` library module provides the local on-device OpenCV processing layer (`com.example.cvbackend`):

```text
app/src/main/java/com/example/cvbackend/
├── core/            # CvErrorCode, CvException hierarchy, CvLogger, DispatcherProvider
├── opencv/          # OpenCvManager, OpenCvState, OpenCVLoader.initLocal() & LifecycleObserver
├── models/          # CvResult, ProcessingMetadata, Configs, Contour/Shape/Segmentation/Pipeline models
├── utils/           # BitmapMatConverter, ImageValidator, Mat.use { } resource cleanup extensions
├── preprocessing/   # ImagePreprocessor (resize, color space, denoise, normalize) & ImageFilterProcessor
├── detection/       # EdgeAndContourAnalyzer (Canny + contours), ShapeDetector, ObjectDetector (Cascade + Template)
├── segmentation/    # ImageSegmenter (Otsu, Adaptive/Binary thresholding, morphology, connected components)
└── processing/      # ImageProcessingService (unified coroutine pipeline & single-stage APIs)
```

## Setup & Verification

1. **Requirements**: JDK 17+, Android SDK (`compileSdk = 34`, `minSdk = 24`).
2. **Configure `local.properties`** (not committed):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. **Build & Run Unit Tests**:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```
4. **Run On-Device OpenCV Instrumented Tests** (with a device/emulator connected):
   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```
