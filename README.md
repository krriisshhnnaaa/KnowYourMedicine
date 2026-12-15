# KnowYourMedicine

A Kotlin Android project using the **OpenCV Android SDK** (`:app` CV backend) and a **Jetpack Compose + CameraX** frontend (`:frontend`) that scans the back of medicine packages, infers active drugs via OpenCV preprocessing/segmentation + on-device OCR, and queries **Gemini 3.5 Flash** (`models/gemini-3.5-flash:generateContent`) to calculate a compatibility percentage for the user's illness.

## Project Modules

### 1. `:frontend` — Android Application (`com.example.knowyourmedicine`)

```text
frontend/src/main/java/com/example/knowyourmedicine/
├── MainActivity.kt                  # Compose entry point & 3-step workflow host
├── scanner/
│   ├── ScanModels.kt                # InferredDrug, MedicineScanResult models
│   ├── TextRecognizerAdapter.kt     # On-device ML Kit text recognition adapter
│   ├── DrugInferenceEngine.kt       # Active ingredient, brand alias, dosage & fuzzy matching
│   └── MedicineScanProcessor.kt     # OpenCV ImageProcessingService pipeline + OCR + drug inference
├── gemini/
│   ├── GeminiModels.kt              # CompatibilityAnalysis, DrugCompatibilityAssessment & REST DTOs
│   ├── ApiKeyStore.kt               # SharedPreferences + BuildConfig Gemini API key provider
│   └── GeminiCompatibilityService.kt# Gemini 3.5 Flash REST client returning compatibility %
└── ui/
    ├── MedicineUiState.kt           # Step & UI state models
    ├── MedicineScannerViewModel.kt  # End-to-end scan -> illness -> Gemini 3.5 Flash ViewModel
    ├── theme/Theme.kt               # Material 3 clinical theme
    ├── components/
    │   ├── CameraUtils.kt           # CameraX ImageProxy & gallery Uri bitmap helpers
    │   └── ApiKeySettingsDialog.kt  # In-app Gemini API key configuration dialog
    └── screens/
        ├── ScannerScreen.kt         # CameraX live scanner + framing guide + gallery upload
        ├── ReviewAndIllnessScreen.kt# Detected drugs review, OpenCV diagnostics & illness prompt
        └── CompatibilityResultScreen.kt # Compatibility percentage gauge, drug breakdown & warnings
```

### 2. `:app` — Computer Vision Backend (`com.example.cvbackend`)

The `:app` library module provides the local on-device OpenCV processing layer (`com.example.cvbackend`):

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
   GEMINI_API_KEY=your_google_ai_studio_api_key
   ```
   *(Alternatively, you can enter or update the Gemini API key in-app via the key icon in the top bar.)*
3. **Build & Run Unit Tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest :frontend:testDebugUnitTest :frontend:assembleDebug
   ```
4. **Run On-Device OpenCV Instrumented Tests** (with a device/emulator connected):
   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```
