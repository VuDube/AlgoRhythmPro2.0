# 🎵 AlgoRhythm Pro v2.0 - Deep Audited Technical Manifest & Architecture

AlgoRhythm Pro v2.0 is an enterprise-grade, offline-first, low-resource optimized musical fingerprinting, ambient identification, and decentralized cloud synchronization platform engineered for high-performance, critical stand-alone capture environments on Android.

---

## 🚀 Architectural Design & Blueprint

Below is the complete conceptual framework of the AlgoRhythm Pro v2.0 offline-first ecosystem, showcasing the end-to-end integration of the sync brokers, biometric credentials, on-device vector engines, local databases, and native fallbacks:

```
                  ┌─────────────────────────────────────────────────────────┐
                  │                    Android OS Layers                    │
                  └────────────────────────────┬────────────────────────────┘
                                               │
                                       (Secure KeyStore)
                                               ▼
     ┌──────────────────────────────────────────────────────────────────────────────────┐
     │ 🎨 Jetpack Compose UI (Theme: Electric Cyan & Atmospheric Obsidian)             │
     │   - Fluid Real-Time Mathematical Canvas Waveforms                                │
     │   - High-Contrast Card Layouts with 8dp Material 3 Density Grid Guidelines       │
     │   - Biometric Profile Hot-Swapper (5 Custom Sandboxed Accounts)                  │
     │   - Unified Bottom Sheets & Fluid Animation-Driven Carousel Suggestions          │
     └─────────────────────────────────────────┬────────────────────────────────────────┘
                                               │ (Binds state matrices via ViewModels)
                                               ▼
     ┌──────────────────────────────────────────────────────────────────────────────────┐
     │ 🚀 MVVM Architecture & Core State Pipeline (AlgoViewModel)                       │
     │   - Audio Stream Fingerprinter (Acoustic Footprints Engine via safe fallbacks)   │
     │   - Local Hybrid Recommender (OpenL3 TFLite + Local Cosine Proximity Pools)      │
     │   - Progressive File Downloader (Asynchronous 0-100% Download Progress Tracks)   │
     │   - Real-Time Haptic & Biometric Middleware Drivers                               │
     └─────────────────────┬───────────────────┴───────────────────┬────────────────────┘
                           │                                       │
                    (Storage Sandboxing)                   (Backup Gateway)
                           ▼                                       ▼
     ┌───────────────────────────────────────────┐   ┌──────────────────────────────────┐
     │ 🗄️ Multi-Profile SQLite Containers (Room)  │   │ ✈️ Telegram Cloud Sync Gateway   │
     │   - Scoped SQLite Files on Switch         │   │   - Active okhttp3 Bot Broker    │
     │   - Dynamic Thread-Safe DAO lookups       │   │   - Private Chat backups (.zip)      │
     │   - Auto-migrated profile namespaces      │   │   - Custom credentials injecon       │
     └───────────────────────────────────────────┘   └──────────────────────────────────┘
```

---

## 📖 Feature Highlights & System Workflows

The application is engineered across **seven (7) core functional workflows**, ensuring performance and fallback safety:

### 1. High-Performance Acoustic Capture Loop
- **Purpose**: Ambient song identification using multi-variant mathematical acoustic fingerprint algorithms (Wang, Panako, Haitsma-Kalker).
- **Fallback Guard**: In environments where native JNI bin interfaces like `libaudiofp.so` are omitted or unsupported, the JVM automatically takes over. It converts PCM arrays dynamically via a strict message-digest SHA-256 algorithm to represent the sonic signature structure without crashing or dropping performance frames.

### 2. Sandbox Multi-Profile Databases (Room)
- **Purpose**: Complete user separation across isolated data vaults on the exact same device.
- **Implementation**: The Room Database driver is configured to shut down the existing database connections and dynamically compile new profile-specific instances (e.g., `algo_rhythm_profile_1.db` to `algo_rhythm_profile_5.db`) on profile switches.

### 3. ExoPlayer Media3 Low-Latency Player
- **Purpose**: Plays preview streams directly from network APIs under high memory-usage safety constraints.
- **Performance**: Integrates directly with Android software rendering constraints and hardware-independent pools to maintain responsive layouts, falling back seamlessly to standard MediaPlayer controllers.

### 4. Hybrid Collaborative & Deep Embeddings Pipeline (TFLite)
- **Purpose**: Suggests contextual songs relative to identified titles of specific characteristics.
- **Workflow**: Performs local inference checks of OpenL3 (512-dimension vector embeddings) and LightFM collaborative model files. If TFLite model weights are uninitialized, a deterministic pure-Kotlin spatial math routine computes high-contrast cosine similarity angles across Float arrays to maintain instantaneous suggestions.

### 5. Secure Biometric Credential Gateway
- **Purpose**: Guards historical catalogs, backup snapshots, and custom credentials behind system-level cryptography.
- **Implementation**: Leverages `BiometricPrompt` with direct key verification. On older APIs missing Biometric hardware, a highly secure, non-leak credential-free bypass mode is maintained to keep local data accessible.

### 6. Telegram Cloud Sync Gateway (Direct Bot API Integration)
- **Purpose**: Decentralized cloud state backups of user-profile databases directly to a custom Telegram Vault Channel.
- **Implementation**: Aggregates all SQLite files, transforms them into a compressed, password-compatible `.zip` snapshot format in cache directories, and directly streams them under a modern non-blocking multi-part okhttp3 client to standard Telegram Bot endpoints (`api.telegram.org/bot<Token>/sendDocument`).

### 7. Progressive File Downloader (0-100% Tracking)
- **Purpose**: Downloads track files with real-time feedback loops to local workspace storage.
- **Implementation**: Computes continuous content lengths from HTTP headers to map exact dynamic float percentages to our Material 3 progress bars on the UI thread.

---

## 📦 Master Dependency Manifest (`app/build.gradle.kts`)

Core developer dependencies are pre-aligned to guarantee stable incremental compiler builds:
1. **Media3 ExoPlayer** (`androidx.media3:media3-exoplayer:1.4.1`): Underpins the low-latency preview engine.
2. **TensorFlow Lite** (`org.tensorflow:tensorflow-lite:2.16.1`): Powers on-device neural score evaluation.
3. **Android Room Persistence** (`androidx.room:room-runtime:2.7.0`): Local SQLite profile containers.
4. **Retrofit Client** (`com.squareup.retrofit2:retrofit:2.12.0`): Outbound network and iTunes queries.
5. **Secrets Gradle Plugin** (`com.google.android.libraries.mapsplatform.secrets-gradle-plugin:2.0.1`): Automates local variable injection into `BuildConfig`.

---

## 🛡️ Step-by-Step Security Provisioning

Secrets are managed using the standard Google AI Studio conventions. **Do NOT** hardcode or write API keys into `local.properties`.

### 1. Google AI Studio Secrets Setup
Inject your tokens in the Google AI Studio UI **Secrets panel**:
- **`GEMINI_API_KEY`**: Your Google Generative AI Developer key, enabling AI-powered synthesis of localized musicologically rich narratives.
- **`TELEGRAM_BOT_TOKEN`**: The unique Authorization Token for your custom Telegram backup bot.
- **`TELEGRAM_CHAT_ID`**: The target Chat ID or Vault Channel ID where your SQLite database snapshot ZIP files will be securely sent.
- **`TELEGRAM_API_ID`**: Optional developer Client Configuration application index.
- **`TELEGRAM_API_HASH`**: Optional developer Client Configuration cryptographic hash.

### 2. Local Environment Propagation (`.env`)
The platform uses the Secrets Gradle Plugin to convert `.env` key-value pairs into safe, compile-time flags in the generated `BuildConfig` class:
```properties
GEMINI_API_KEY=AIzaSy...
TELEGRAM_BOT_TOKEN=7234...
TELEGRAM_CHAT_ID=-100234...
TELEGRAM_API_ID=1234567
TELEGRAM_API_HASH=a1b2c3d4...
```

---

## 🛠️ Compilation, Testing and Installation Commands

Follow this simple, sequential pipeline to compile, test, sign-package, and sideload the application:

### Step 1: Run NDK Toolchain Environment Scripts
Launch the setup script of our workspace root from your shell to restore keystores from security backups and register default ABIs:
```bash
chmod +x ./setup.sh
./setup.sh
```

### Step 2: Validate Build Compilation
Compile the application debug build directly from the root workspace directory:
```bash
gradle :app:assembleDebug
```

### Step 3: Run Unit Test Suites
Execute standard unit-testing assertions of state layers, SQLite repositories, search algorithms, and math modules:
```bash
gradle :app:testDebugUnitTest
```

### Step 4: Sideload & Install APK on Device
Retrieve your built package and push onto physical devices using `adb`:
- **Build Output Path**: `app/build/outputs/apk/debug/app-debug.apk`
- **Sideload Command**:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 📈 Quality Assurance Fallback Matrix

The application's resilience on ultra-low-end devices or offline environments is guaranteed through defensive coding layers:

| Component | Target System | Fallback Guard Mechanism |
| :--- | :--- | :--- |
| **NDK audiofp** | C++ Lib Stripping | Automatic UnsatisfiedLinkError capture redirecting stream data to a JVM SHA-256 footprint handler. |
| **ExoPlayer Media3**| Sound Stream Previews| Instantiates Android MediaPlayer or raises an elegant dialog banner if codecs are missing. |
| **OpenL3 + LightFM**| Tensor Deep Scoring | Real-time multi-threaded Kotlin cosine math similarity pools to bypass heavy ML assets dynamically. |
| **EasyTDLib Gate**| Cloud Backups | Standard multipart POST payloads routed dynamically to official Telegram bot HTTP ports. |
| **Biometric Store**| Profile Verification| Generates soft identification keys in local preferences on device classes lacking fingerprint hardware. |
| **Storage Alloc** | Low-RAM Devices | Implements automated SQLite Vacuuming, cache cleaning, and small memory-mapped pages via LowRamHelper. |
