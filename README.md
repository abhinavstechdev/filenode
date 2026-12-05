# FileNode

> A Nothing OS & Swiss Minimalism inspired Android file manager, archive suite, storage analyzer, and encrypted private vault built with Kotlin and Jetpack Compose.

FileNode combines industrial dot-matrix aesthetics and precision mechanical motion with practical local file management, multi-format archiving, high-speed storage diagnostics, a visual universal file/folder picker, LAN web sharing, and an isolated AES-256-GCM private vault.

---

## Screenshots

| Home Dashboard | File Explorer | Tools | Storage Analyzer |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/screen-home.png" alt="FileNode Home Dashboard" width="210" /> | <img src="docs/screenshots/screen-files.png" alt="FileNode File Explorer" width="210" /> | <img src="docs/screenshots/screen-tools.png" alt="FileNode Tools" width="210" /> | <img src="docs/screenshots/screen-analyzer.png" alt="FileNode Storage Analyzer" width="210" /> |

---

## Features

### Home Dashboard & Motion Design System
- **Signature Launch & Bento Layout**: Sequential 9-dot logo illumination, animated 5×7 dot-matrix clock, live dotted storage capacity ring, quick shortcuts, bookmarks, and recent files.
- **Cohesive Motion Choreography**: Precision spring physics, shared-bounds container transitions, tactile press-scale feedback, and directional screen transitions.
- **Granular Motion Controls**: Switch between `Full`, `Balanced`, `Minimal`, and `Reduced` presets, adjust animation speed scale, toggle haptic feedback, or follow the system animator scale.
- **Themes & Personalization**: `Follow System`, `Light`, `Dark`, and pure `AMOLED` themes with customizable accent colors and re-orderable dashboard tiles/tools.

### File Explorer & Universal Selection System
- **Full Storage Browsing**: Multi-tab directory browsing, list/grid views, sorting, category filters, bookmarks, workspaces, Recycle Bin recovery, and a dedicated **Hidden Explorer**.
- **Visual File & Folder Picker**: Integrated `UniversalFilePickerSheet` and interactive selection cards replace manual path typing across every tool—supporting single/multi-file, single/multi-folder, destination folder validation (space & collision checks), quick locations, and file-type filtering.
- **Global Search**: Search across accessible internal/external storage with category filters, regex support, saved queries, and recent search history.

### Storage Analyzer & Cleanup
- **Storage Breakdown & X-Ray**: Inspect space distribution across Apps, Videos, Images, Documents, Archives, and Others, plus hierarchical Folder X-Ray drill-down.
- **Actionable Cleanup Views**: Quickly locate **Duplicate Files** (SHA-256 verified), **Large Files**, **Old Files**, **Empty Folders**, **Unused Archives**, and app-accessible cache for batch cleanup.

### Archive Manager
- **Create & Extract**: Supports `.zip` (including password-protected AES encryption and split parts), `.7z`, `.tar`, `.tar.gz` / `.tgz`, `.tar.bz2` / `.tbz2`, and `.tar.xz` / `.txz`, plus `.rar` inspection.
- **Archive Inspection & Background Queue**: Preview archive contents prior to extraction and monitor long-running operations in the **Operations Queue**.

### Private Vault & Silent Defence System
- **AES-256-GCM Encryption**: Encrypts files and folder metadata into isolated vault storage with zero plaintext leakage to media galleries or pickers.
- **Multi-Modal Authentication**: Supports **PIN**, **Password**, **3×3 Pattern**, and hardware-backed **Biometric Unlock** (`BiometricPrompt`), plus failed-attempt lockouts, auto-lock timeouts, background auto-lock, and `FLAG_SECURE` screen/preview protection.
- **Concealed Owner Security Console**: Accessible only inside a verified Genuine Vault session, allowing an optional secondary duress credential with three configurable modes:
  - **Mode A · Decoy Vault**: Opens an isolated, realistic decoy vault while keeping genuine encrypted files locked and hidden.
  - **Mode B · Emergency Destruction**: Cryptographically shreds genuine vault payloads and keys upon duress unlock.
  - **Mode C · Destruction + Decoy**: Destroys genuine vault keys and encrypted files, then opens the independent decoy vault.

### Integrated Utilities & Universal Viewer
- **Universal File Viewer**: Inline Image viewer (pinch-to-zoom & pager), Audio player (dot-matrix waveform visualizer), Video player, PDF page renderer, Text/Code editor, Hex byte viewer, APK manifest/permission inspector, and file properties dialog.
- **LAN HTTP Wireless Share**: Start a local HTTP server to browse folders, download files, and upload items directly from a desktop or mobile browser using a matching FileNode web UI.
- **Productivity & Security Tools**:
  - **Checksum & Integrity**: Compute and verify MD5, SHA-1, SHA-256, and SHA-512 hashes.
  - **Batch Rename**: Live-preview prefix, suffix, find/replace, and sequential numbering rules.
  - **File Compare**: Side-by-side size, hash, and line-level diff comparison.
  - **Split / Merge**: Split large files into fixed-size parts and reassemble `.partXXX` chunks.
  - **Metadata Strip**: Remove EXIF/metadata from images.
  - **Smart Auto Rules**, **File Timeline**, **App & APK Manager**, and **Local Terminal Utility**.

### Android Home Screen Widgets
FileNode includes **7 native, customizable Android Home Screen Widgets** designed with the Nothing OS + Swiss Minimalism + Bento aesthetic (`Light`, `Dark`, `AMOLED`, and `Glass` themes):

| Widget | Default Size | Supported Sizes | Capabilities |
| :--- | :---: | :---: | :--- |
| **Storage Ring** | `2×2` | `1×1 · 2×2 · 4×2` | Single/double dotted circular storage gauge, dot-matrix percentage, free/total capacity, manual refresh, and Storage Analyzer deep link |
| **Quick Launch** | `4×2` | `2×2 · 4×1 · 4×2 · 4×4` | 4 configurable Bento shortcuts to Files, Archive, Hidden Explorer, Vault, Analyzer, Tools, Search, Cleanup, and more |
| **Quick Actions** | `4×2` | `2×2 · 4×1 · 4×2 · 4×4` | Direct home-screen triggers for Create Folder, Create File, Compress, Search, Extract, Import, Batch Rename, Checksum, and Network Share |
| **Recent Files** | `2×3` | `2×2 · 2×3 · 4×2 · 4×3 · 4×4` | Configurable recent opened/modified/downloads/archives list with category filters, privacy masking, and direct viewer opening |
| **Pinned Folders** | `2×3` | `2×2 · 2×3 · 4×2 · 4×4` | Direct folder shortcuts synced with FileNode bookmarks or per-widget custom collections with item counts |
| **Smart Cleanup** | `4×3` | `2×2 · 4×2 · 4×3 · 4×4` | Reclaimable space summary, dotted category bar, scan timestamp, Scan Now, and safe Review & Clean deep link |
| **Operation Monitor** | `4×2` | `2×2 · 4×2 · 4×3 · 4×4` | Live dotted progress ring for active transfers/archives/scans with Pause/Resume and Queue controls |

<img src="docs/screenshots/widget_config.png" alt="FileNode Widget Configuration & Live Preview" width="230" />

- **Adding & Configuring Widgets**: Open **Settings → Home Screen Widgets** inside FileNode to preview all 7 widgets, pin them to your home screen (on supported launchers), or long-press your Android home screen → **Widgets** → **FileNode**. Every widget instance maintains its own theme, accent, opacity, corner rounding, typography, and content settings.
- **Privacy & Battery Efficiency**: Widgets never expose Private Vault filenames, thumbnails, or concealed security settings, exclude hidden files by default, and support global filename/size masking and auth-on-open. Updates are event-driven and throttled to avoid background scanning or launcher lag.

---

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose & Material 3 (`androidx.compose.bom`), Navigation Compose, Coil
- **Architecture**: MVVM (`FileNodeViewModel` + specialized domain engines + `StateFlow`)
- **Storage & Preferences**: AndroidX DataStore Preferences, `DocumentFile` / `FileProvider`
- **Security & Auth**: AndroidKeyStore, AES-256-GCM (`javax.crypto`), AndroidX Biometric (`androidx.biometric`)
- **Compression**: Zip4j, Apache Commons Compress, Tukaani XZ
- **Testing**: JUnit 4, Robolectric, Jetpack Compose UI Test, Kotlinx Coroutines Test

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                    # Edge-to-edge host, navigation shell, and FLAG_SECURE control
├── data/
│   ├── engine/
│   │   ├── StorageAndFileEngine.kt    # Directory browsing, file ops, search, checksums, compare, split/merge
│   │   ├── StorageAnalyzerEngine.kt   # Storage scanning, Folder X-Ray, SHA-256 duplicate detection
│   │   ├── ArchiveEngine.kt           # Multi-format archive creation, listing, and extraction
│   │   ├── VaultCryptoEngine.kt       # AES-256-GCM encryption, decoy isolation, and duress handling
│   │   └── AppManagerAndNetworkEngine.kt # Installed app/APK inspection & LAN HTTP server/web UI
│   ├── model/                         # Domain models and preference state
│   └── prefs/                         # DataStore-backed preferences repository
├── ui/
│   ├── FileNodeViewModel.kt           # Unified state orchestration across engines
│   ├── theme/                         # Theme palettes (Light/Dark/AMOLED), typography, MotionSystem
│   ├── components/                    # Dot-matrix clock, motion primitives, pattern lock, universal picker & cards
│   └── screens/                       # Feature screens, viewers, vault lock/unlocked views & concealed console
└── util/                              # Formatting and helper utilities
```

---

## Requirements & Permissions

- **Min SDK**: `24` (Android 7.0)
- **Target / Compile SDK**: `36`
- **JDK**: Java 11+ (Gradle toolchain)

Declared permissions in `AndroidManifest.xml`:
- `MANAGE_EXTERNAL_STORAGE` (and `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` for `maxSdkVersion="29"`): Full internal/external file browsing, hidden files, and archive management.
- `USE_BIOMETRIC`: Hardware-backed Private Vault unlocking.
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`: Local LAN HTTP file sharing server.

---

## Getting Started

1. **Clone the repository**
   ```bash
   git clone <your-repo-url>
   cd FileNode
   ```

2. **Open in Android Studio** (or build via CLI)
   - Sync Gradle using the included wrapper and version catalog (`gradle/libs.versions.toml`).
   - Run the debug build:
     ```bash
     ./gradlew assembleDebug
     ```

3. **Run Unit & UI Tests**
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
   Test coverage includes:
   - `VaultCryptoEngineTest` — AES-256-GCM encryption, decoy isolation, and duress modes
   - `VaultUiFlowTest` — PIN setup, lock/unlock, and Mode C duress flows
   - `UniversalSelectionSystemTest` — Picker cross-folder selection, validation, and vault restriction
   - `MotionSystemTest` — Motion presets, reduced motion rules, clock, and launch overlay
   - `AppWideMotionAuditTest` — End-to-end motion integration, decoy visual parity, and tool state retention
   - `ContextAwareFabTest` — Context-aware FAB visibility and actions across Home, Files, Vault, Archive, Hidden Explorer, and Network Share
   - `WidgetSystemTest` — Per-widget configuration persistence, Light/Dark/AMOLED palette resolution, privacy masking, and adaptive `RemoteViews` rendering
