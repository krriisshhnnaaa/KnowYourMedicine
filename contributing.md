# Contributing Guidelines

Thank you for your interest in contributing to this Android Kotlin + OpenCV Computer Vision Backend!

---

## 1. Prerequisites

- **JDK**: 17 or newer
- **Android SDK**: `compileSdk = 34`, `minSdk = 24`
- **Build System**: Gradle 8.7 (use the included `./gradlew` / `.\gradlew.bat` wrapper)
- **Git**

---

## 2. Local Setup

1. **Fork & Clone** the repository:
   ```bash
   git clone https://github.com/<your-username>/<repo-name>.git
   cd <repo-name>
   ```
2. **Configure `local.properties`** in the project root (this file is gitignored):
   ```properties
   # Windows example:
   sdk.dir=C\:\\Users\\<YourUser>\\AppData\\Local\\Android\\Sdk

   # macOS/Linux example:
   # sdk.dir=/Users/<YourUser>/Library/Android/sdk
   ```
3. **Verify the build and unit tests**:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```
4. **(Optional) Run on-device OpenCV tests** with a connected Android device or emulator:
   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```

---

## 3. Coding Conventions & Architecture Rules

Please follow these rules when adding or modifying code:

1. **Backend-Only Scope**:
   - Do **not** add UI components (Activities, Fragments, XML layouts, or Jetpack Compose screens) to this module.
2. **Thread Safety & Coroutines**:
   - Never block the Android main thread. Run all OpenCV operations through `DispatcherProvider.default` and initialization/I/O through `DispatcherProvider.io`.
   - Always rethrow `CancellationException` inside coroutine wrappers.
3. **Native Memory Management**:
   - Every OpenCV `Mat`, `MatOfPoint`, `MatOfPoint2f`, `MatOfRect`, or `MatOfByte` allocated inside a method **must** be released deterministically using `.use { ... }` or a `try/finally` block.
   - If a method returns a `Mat` or wrapper (`EdgeAnalysisOutput`, `SegmentationOutput`), document clearly that the caller owns and must release/close it.
4. **Input & Configuration Validation**:
   - Validate all `Bitmap`, `Mat`, and `ByteArray` inputs via `ImageValidator`.
   - Add a `validate()` method to any new configuration data class and throw `InvalidConfigurationException` for invalid parameters.
5. **Error Handling & Results**:
   - Public service methods in `ImageProcessingService` must return `CvResult<T>` rather than leaking raw OpenCV exceptions.
   - Use `CvLogger` instead of `println` or direct `android.util.Log` calls in business logic so unit tests remain framework-independent.
6. **Documentation**:
   - Add KDoc comments to all public classes, interfaces, and methods.

---

## 4. Branching & Pull Request Workflow

1. Create a descriptive feature or fix branch from the repository's default branch:
   ```bash
   git checkout -b feat/<short-description>
   # or: fix/<short-description>
   ```
2. Keep changes focused on a single feature or bug fix.
3. Add or update unit tests in `app/src/test/java/com/example/cvbackend/` (and instrumented tests in `app/src/androidTest/` for native OpenCV behavior).
4. Ensure `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` passes with zero errors before committing.
5. Use clear, conventional commit messages (e.g., `feat: add adaptive bilateral denoising filter`, `fix: release intermediate Lab Mat on CLAHE error`).
6. Push to your fork and open a Pull Request describing:
   - **What changed** and **why**
   - **How it was tested** (exact Gradle commands and results)
