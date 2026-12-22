# AntiGem · Shizuku-Next 14.0.44-next · Liquid Glass Phone Control

A derived build of [`antigem/antigem`](https://github.com/antigem/antigem) (GPL-3.0) focused on
**no-root phone control via Shizuku-Next `v14.0.44-next`** and an **Apple-style Liquid Glass UI**
for the virtual-screen phone control surface.

## Base & target

| Item | Value |
| --- | --- |
| Upstream base | `antigem/antigem` (`main`, GPL-3.0) |
| Shizuku-Next target | `v14.0.44-next` (`rushiranpise/Shizuku-Next`), released 2026-12-16 |
| Provider package | `moe.shizuku.privileged.api` |
| Minimum version code | `2304` (`versionName = 14.0.44-next`) |
| Release tag | https://github.com/rushiranpise/Shizuku-Next/releases/tag/v14.0.44-next |
| APK | https://github.com/rushiranpise/Shizuku-Next/releases/download/v14.0.44-next/shizuku-v14.0.44-next.apk |
| APK SHA-256 | `aa878ddae689c1b2417e1d6b13432ffa073b09df381b5baa5f42aca04d80d065` |
| Phone in use | `14.0.47-next` installed (newer, API-compatible with the `2304` floor) |
| Shizuku API dependency | `dev.rikka.shizuku:api:13.1.5` / `provider:13.1.5` (unchanged) |

A local copy of the target APK is kept at
`/data/user/0/ai.antigem/files/home/projects/antigem-lg-ref/shizuku-v14.0.44-next.apk` (outside git).

## What this build changes

1. **Bundled Shizuku-Next `v14.0.44-next` APK**
   - `app/src/main/assets/shizuku/shizuku-v14.0.44-next.apk` (SHA-256
     `aa878ddae689c1b2417e1d6b13432ffa073b09df381b5baa5f42aca04d80d065`) is packaged inside AntiGem.
   - `ShizukuShell.openShizuku()` opens Android's package installer for the bundled APK when
     Shizuku is missing, or when an installed Shizuku-Next build is older than `v14.0.44-next`.
   - `ShizukuShell.bundledApkFile()` copies the asset to `filesDir/shizuku/` (shareable via
     AntiGem's existing `FileProvider` authority `${applicationId}.fileprovider`), verifies the
     SHA-256, and `ShizukuShell.installBundled()` launches the system installer (or opens
     *Install unknown apps* for AntiGem first when needed).
   - No new Android permission is needed: `REQUEST_INSTALL_PACKAGES` and the FileProvider are already
     declared in `AndroidManifest.xml` / `res/xml/file_paths.xml` (`<files-path>` covers `filesDir`).

2. **`app/src/main/java/ai/antigem/data/adb/ShizukuShell.kt`**
   - Pins the Shizuku-Next compatibility floor (`NEXT_VERSION_NAME = "14.0.44-next"`, `NEXT_VERSION_CODE = 2304`).
   - Reads the installed app's `versionName` / `versionCode` and exposes `isNext`, `nextSupported`,
     `versionName`, `versionCode` and `displayLabel` on `Status`.
   - `ready` requires `nextSupported` for Shizuku-Next builds; older `-next` builds get a clear
     update message pointing at the `v14.0.44-next` release. Non-Next Shizuku services
     (e.g. root managers such as FolkPatch) keep working as before.
   - `DOWNLOAD_URL` points to the Shizuku-Next release tag.

3. **`app/src/main/java/ai/antigem/ui/settings/AdbConnectScreen.kt`** and **`assets/i18n/en.json`**
   - Settings → ADB Connect → Shizuku shows "Shizuku-Next needs an update" with an
     **Install bundled Shizuku-Next 14.0.44-next** button when the installed `-next` build is older
     than `2304`; the existing "Get Shizuku" button installs the bundled APK when none is installed.

4. **`app/src/main/java/ai/antigem/ui/vscreen/VScreenScreen.kt`**
   - Rebuilds the virtual-screen phone-control preview with the upstream Eta **Liquid Glass**
     primitives (`rememberPane`, `capturePage`, `LocalChatPage`, `uiSurfacePanel`), matching
     Apple's iOS 26 Liquid Glass look: floating frosted top bar with AI-activity pill, rounded
     28 dp live-screen frame, floating glass composer pill, and an iOS-style glass action dock.
   - Uses the existing `uiSurfacePanel` capability gate, so it degrades gracefully to a flat
     themed surface when blur effects are off or unsupported (API < 33 / low RAM).
   - Apps sheet uses a 28 dp Apple-style rounded top and tinted glass card.
   - All existing actions, strings (`L.vscreen.*`), accessibility labels and safety checks are preserved.

## Design references

- `docs/eta_ui_guide/PROGRESS.md` and `02-glass-and-interactions.md` (upstream Eta Liquid Glass plan)
- `app/src/main/java/ai/antigem/ui/components/ChatBackdropCore.kt` (`uiGlassPanel` / `uiSurfacePanel`)
- `docs/vscreen/00-README.md` and `04-preview-ui.md` (virtual display and preview architecture)

## Verification status

Sources were checked and edited; **no Gradle build, lint, install or emulator run was performed**,
in accordance with upstream `AGENTS.md` (verification requires an explicit request in the prompt).
Ask before building or installing on the phone.
