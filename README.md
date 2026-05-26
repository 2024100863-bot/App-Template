# App-Template

> An Android web-shell. Ship an HTML/JS/CSS interface as a real Android app — without writing native UI code.

App-Template is a small Kotlin / Jetpack Compose project whose entire purpose is to disappear. You put a folder of static files in the right place, and the project produces an APK that loads your interface full-screen, with real native permissions to the camera, microphone, geolocation, file system, and more.

```
┌──────────────────────┐          ┌──────────────────────┐
│   Your Web App       │          │   WebView Shell      │
│   HTML · CSS · JS    │ ───────▶ │   Kotlin · Compose   │
│   in interface_here/ │  loaded  │   MainActivity →     │
│                      │   via    │   WebViewScreen      │
└──────────────────────┘          └──────────────────────┘
```

---

## Table of Contents

- [§00 — What this is](#00--what-this-is)
- [§01 — Before you begin](#01--before-you-begin)
- [§02 — Get the source](#02--get-the-source)
- [§03 — Anatomy of the project](#03--anatomy-of-the-project)
- [§04 — First build & run](#04--first-build--run)
- [§05 — Drop in your web app](#05--drop-in-your-web-app)
- [§06 — Make it yours: branding](#06--make-it-yours-branding)
- [§07 — The JavaScript bridge](#07--the-javascript-bridge)
- [§08 — Permissions reference](#08--permissions-reference)
- [§09 — Theming the chrome](#09--theming-the-chrome)
- [§10 — Build & distribute](#10--build--distribute)
- [§11 — Troubleshooting](#11--troubleshooting)
- [§12 — Appendix & versions](#12--appendix--versions)

---

## §00 — What this is

App-Template is a deceptively small Android project. Internally it is a single-Activity Kotlin / Jetpack Compose application. The Activity hosts `WebViewScreen`, which mounts an Android `WebView`, wires it to a local `WebViewAssetLoader`, and loads `index.html` out of the app's bundled assets. The WebView is configured for general-purpose modern web work: JavaScript, DOM storage, IndexedDB, service workers, autoplay media, geolocation, file pickers, and a small Kotlin↔JS bridge exposed on `window.AndroidBridge`.

**You will not write Kotlin to ship a typical app with this template.** You will edit three things — a folder of static files, an app name, and an app icon — and you will have an Android binary.

### What works out of the box

- Service Workers (PWA caching)
- Geolocation (`navigator.geolocation`)
- Camera + microphone (`getUserMedia()`)
- File picker (`<input type="file">`)
- File export to disk (`window.AndroidBridge.saveFile()`)
- `window.open()` for popups
- Mixed HTTPS + HTTP content
- Autoplay `<video>` / `<audio>` without user gesture
- `console.log` piped to Logcat

### Naming quirk to be aware of

The project name is `App_Template` in `settings.gradle.kts`, the Kotlin package is `com.example.makeshell`, and the launcher label is "Make Shell". All three are placeholders — see [§06](#06--make-it-yours-branding) to rename them.

---

## §01 — Before you begin

| Requirement       | Version                         | Why                                                                                                  |
| ----------------- | ------------------------------- | ---------------------------------------------------------------------------------------------------- |
| Android Studio    | Ladybug or newer (2024.2+)      | Bundles the Android SDK, AVD emulator, and a JDK that satisfies Gradle.                              |
| JDK 17+           | Auto-provisioned                | The wrapper uses the Foojay toolchain resolver, so Gradle will fetch a matching JDK on first run.    |
| Git               | Any recent                      | To clone the template. GitHub "Download ZIP" also works.                                             |
| A test device     | Android 7.0+ (API 24)           | A physical phone with USB debugging, or an emulator from Android Studio's Device Manager.            |

> **Disk space:** the first Gradle sync downloads the Android Gradle Plugin, the Kotlin compiler, the Compose BOM, and several hundred megabytes of dependencies. Budget ~3 GB.

> **Windows users:** the repository ships `gradlew` (Unix) and `gradlew.bat` (Windows). If your terminal can't find `gradlew.bat`, your shell is probably PowerShell or Git Bash — see [§11](#11--troubleshooting).

---

## §02 — Get the source

```bash
# 1 — Clone the template
git clone https://github.com/2024100863-bot/App-Template.git my-app

# 2 — Step in
cd my-app

# 3 — Open it from disk in Android Studio:
#     File → Open → select the my-app/ folder
```

The first time Android Studio opens the folder, it will run a Gradle sync. Watch the bottom-right status bar; expect several download steps before the green check.

You should see two top-level Gradle modules — the root project and `:app` — and a green Run arrow active in the toolbar. If you see red squiggles in Kotlin files, the sync hasn't finished yet.

---

## §03 — Anatomy of the project

```
my-app/
├── build.gradle.kts            # root build script — leave alone
├── settings.gradle.kts         # project name lives here
├── gradle.properties           # JVM memory + Kotlin style
├── gradle/
│   ├── libs.versions.toml      # dependency catalogue
│   └── wrapper/…
├── gradlew, gradlew.bat        # Gradle wrapper scripts
└── app/
    ├── build.gradle.kts        # app module build
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml     # permissions + entry point
        │   ├── java/com/example/campos/
        │   │   ├── MainActivity.kt              # 23 lines. The entry.
        │   │   ├── ui/screens/
        │   │   │   └── WebViewScreen.kt         # the engine room
        │   │   └── ui/theme/                    # colors, type, Material theme
        │   └── res/
        │       ├── assets/interface_here/       # ★ YOUR WEB APP GOES HERE ★
        │       ├── mipmap-*/                    # launcher icons
        │       ├── drawable/
        │       ├── values/strings.xml           # app_name lives here
        │       ├── values/colors.xml
        │       └── xml/network_security_config.xml
        ├── androidTest/…
        └── test/…
```

### The three files that matter

- **`MainActivity.kt`** — the launcher. Calls `WebViewScreen()` with a single URL pointing at bundled assets, not the network.
- **`WebViewScreen.kt`** — every native capability lives here: permission forwarding, the `AndroidBridge`, asset loading, service-worker support, network-reconnect callback, file pickers.
- **`AndroidManifest.xml`** — declares the permissions the OS will gate. Edit this if you remove a capability and want to drop the corresponding permission prompt.

> **The `res/assets/` oddity:** Android's asset folder normally lives at `app/src/main/assets/`, but this template puts it inside `res/`. The Gradle build still wires it up — just edit it where you find it.

> **Folder vs. package:** the folders under `java/` are named `com/example/campos/` but every Kotlin file inside declares `package com.example.makeshell`. Both work; Android resolves by the package declaration. Be aware when you grep.

---

## §04 — First build & run

Resist the temptation to start customizing immediately. A clean first run proves your toolchain is intact and gives you a known-good baseline.

1. **Connect a device or start an emulator.** Plug in an Android phone with USB debugging enabled, or open Device Manager in the Studio toolbar and start an AVD.
2. **Press Run (▶).** Studio will compile, install, and launch. The first build is slow — five to ten minutes is normal — because Gradle is downloading the world. Subsequent builds are seconds.
3. **Observe.** The WebView will fill the screen and attempt to load `https://appassets.androidplatform.net/assets/interface_here/index.html`. Until you place an `index.html` in the assets folder, this will be a blank page or an error. **That is expected** — proceed to [§05](#05--drop-in-your-web-app).
4. **Open Logcat.** Filter on tag `MakeShell_JS` to see `console.log` output from your web app, and `MakeShell_WV` for WebView errors. Chrome DevTools also works: visit `chrome://inspect` in desktop Chrome with the device connected.

> **Debug builds only:** WebContents debugging is force-enabled in `MainActivity.kt` via `WebView.setWebContentsDebuggingEnabled(true)`. Disable that call before publishing.

---

## §05 — Drop in your web app

**This is the only step that matters. Everything else is decoration.**

The shell loads exactly one URL on launch, hard-coded in `MainActivity.kt`:

```kotlin
WebViewScreen(
    url = "https://appassets.androidplatform.net/assets/interface_here/index.html",
    onExit = { finish() }
)
```

That URL is not the public internet. `appassets.androidplatform.net` is a virtual host served by `WebViewAssetLoader`, which maps `/assets/…` requests onto the APK's bundled assets folder. So in practice:

```
app/src/main/res/assets/interface_here/
    ├── index.html          # entry point — must exist with this name
    ├── styles.css
    ├── app.js
    ├── assets/
    │   ├── logo.svg
    │   └── …
    └── …                    # any depth, any structure — your choice
```

### Why a virtual HTTPS host?

WebView treats local `file://` URLs as a different security origin than `https://`. That breaks `fetch`, service workers, modern crypto APIs, and most ES modules. By serving your assets over `https://appassets.androidplatform.net` the shell gives your code a real same-origin HTTPS context — as if it were on the web — without ever touching the network.

### Relative paths just work

```html
<link rel="stylesheet" href="styles.css">
<script src="app.js"></script>
<img src="assets/logo.svg">

<!-- fetch() works against your bundle too -->
<script>
  fetch("data/config.json").then(r => r.json())
</script>
```

### Hitting remote APIs

You are free to call out to the public internet from your JavaScript — HTTPS, HTTP, and WebSockets all work, because `network_security_config.xml` permits cleartext traffic for development convenience. **Tighten that file before shipping to production** if you only need HTTPS.

### Single-page apps and routing

The hardware back button is wired to `WebView.goBack()` first and falls back to closing the Activity. If your SPA pushes history entries with `history.pushState`, the back button will navigate them as the user expects.

> **If you rename `interface_here/`,** you must also update the URL string in `MainActivity.kt`. The two are coupled by hand.

> **No hot reload.** Files in this folder are packed into the APK at build time. After editing assets, rebuild to see changes on-device. Builds after the first are fast.

---

## §06 — Make it yours: branding

### 06.1  The display name

Edit `app/src/main/res/values/strings.xml`:

```xml
<resources>
    <string name="app_name">My Cool App</string>
</resources>
```

This is the label that appears under your launcher icon and in the system task switcher.

### 06.2  The launcher icon

Right-click `app/src/main/res/` in Android Studio → **New → Image Asset**. Pick **Launcher Icons (Adaptive and Legacy)**. Studio will generate the correct foreground/background pair across every density bucket (`mipmap-mdpi` through `mipmap-xxxhdpi`) and overwrite the placeholder green Android.

### 06.3  The package name (required for Play Store)

The default package is `com.example.makeshell`. **`com.example.*` is reserved by Google and cannot be uploaded to the Play Store.** For any real distribution you must change it.

1. Open `app/build.gradle.kts` and update `namespace` and `applicationId` to your reverse-DNS identifier — e.g. `com.acme.fieldkit`.
2. In the Project pane, switch the view from *Android* to *Project*. Right-click each folder segment under `java/com/example/makeshell/` and rename them to match.
3. Use **Edit → Find → Replace in Files** to swap `com.example.makeshell` for the new package across every `.kt` file.
4. Re-sync Gradle.

### 06.4  The project name

Cosmetic only — affects the IDE window title and the Gradle build output. In `settings.gradle.kts`:

```kotlin
rootProject.name = "MyCoolApp"
```

> **Don't forget the theme name:** if you keep the Compose theme around, also rename `Theme.MakeShell` in `AndroidManifest.xml` and `Theme.kt` so the names match. Otherwise leave both alone — the WebView covers the theme anyway.

---

## §07 — The JavaScript bridge

Most native interactions happen invisibly: when your JavaScript calls `navigator.geolocation.getCurrentPosition()` or `navigator.mediaDevices.getUserMedia()` or opens an `<input type="file">`, the WebView surfaces a permission dialog and forwards the result. You write standard web code; the shell handles the OS plumbing.

One capability requires an explicit bridge call: **saving a file to disk.** The shell exposes a global object named `AndroidBridge` on `window`.

### `window.AndroidBridge.saveFile(filename, content)`

> *JS → Native*

```
AndroidBridge.saveFile(filename: String, content: String): void
```

Opens the system **Save document** picker pre-populated with `filename`. When the user confirms a destination, the UTF-8 bytes of `content` are written to it via `ContentResolver`. Useful for *Export JSON*, *Download report*, and similar flows.

```js
// from inside your web app
const payload = JSON.stringify({ ok: true }, null, 2);

if (window.AndroidBridge) {
  window.AndroidBridge.saveFile("report.json", payload);
} else {
  // fall back to a browser blob download for desktop testing
  const blob = new Blob([payload], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = "report.json";
  a.click();
}
```

### `window.__nativeNetworkAvailable()`

> *Native → JS*

The shell registers an OS-level network callback and, every time the device regains a connection, invokes `window.__nativeNetworkAvailable()` in your page — if you have defined it. Use this to flush a retry queue, re-subscribe to a WebSocket, or trigger a sync.

```js
window.__nativeNetworkAvailable = function () {
  console.log("Back online — retrying queued work");
  myStore.flushPendingMutations();
};
```

### Capabilities that need no bridge

| Web API                                          | Maps to                                                         |
| ------------------------------------------------ | --------------------------------------------------------------- |
| `navigator.mediaDevices.getUserMedia`            | CAMERA + RECORD_AUDIO runtime prompts on first use              |
| `navigator.geolocation.*`                        | ACCESS_FINE_LOCATION + COARSE                                   |
| `<input type="file">`                            | System document picker, any MIME                                |
| `localStorage`, `indexedDB`                      | Persisted in app sandbox                                        |
| Service Workers / PWA caching                    | Registered via androidx.webkit Service Worker bridge            |
| `window.open`                                    | Allowed; opens in the same WebView                              |
| Autoplay `<video>` / `<audio>`                   | No user gesture required                                        |
| `console.log`                                    | Logcat tag `MakeShell_JS`                                       |

### Adding your own bridge methods

Extend the anonymous bridge object in `WebViewScreen.kt`:

```kotlin
addJavascriptInterface(object : Any() {
    @JavascriptInterface
    fun saveFile(filename: String, content: String) { /* … */ }

    // add new methods here:
    @JavascriptInterface
    fun vibrate(ms: Long) {
        // call into platform APIs…
    }
}, "AndroidBridge")
```

Every method must be annotated with `@JavascriptInterface` or it is invisible from JS. Arguments and return values must be primitive types or strings — pass complex data as JSON.

> **Feature-detect always.** `window.AndroidBridge` only exists inside the shell. In a desktop browser it is `undefined`. Guard with `if (window.AndroidBridge)` so the same code runs on a laptop for development.

> **Security surface.** Anything exposed via `@JavascriptInterface` can be called by any JavaScript running in the WebView — including third-party iframes you load. Keep the surface small.

---

## §08 — Permissions reference

The template requests the full set of permissions a generic web app might need. The OS only prompts the user when a feature is first used at runtime — declaring a permission costs nothing if you never trigger it. **If you know you won't need a capability, remove its line from `AndroidManifest.xml`** to keep your install footprint honest.

| Permission                                          | Purpose                                                                                            |
| --------------------------------------------------- | -------------------------------------------------------------------------------------------------- |
| `android.permission.INTERNET`                       | Required to load remote resources or call APIs. Cannot be removed without breaking `fetch()`.      |
| `android.permission.CAMERA`                         | Enables `getUserMedia({ video: true })`. Remove if your app never uses video capture.              |
| `android.permission.RECORD_AUDIO`                   | Microphone capture for `getUserMedia` and WebRTC. Remove for video-only or zero-AV apps.           |
| `android.permission.MODIFY_AUDIO_SETTINGS`          | Lets the WebView route audio for WebRTC / calls. Remove if you have no real-time audio.            |
| `android.permission.ACCESS_FINE_LOCATION`           | GPS-grade fixes for `navigator.geolocation`. Remove with COARSE if location is not used.           |
| `android.permission.ACCESS_COARSE_LOCATION`         | Cell/Wi-Fi-grade fixes — the fallback when FINE is declined.                                       |

Two `<uses-feature>` declarations mark the camera and microphone as `required="false"` so the app installs on devices without either piece of hardware. Leave these alone unless you want to restrict distribution.

> **Runtime, not install-time.** All permissions in this manifest are *dangerous-class* permissions. The user is only asked when the feature is actually invoked — never on install. You don't need to wire an extra prompt.

---

## §09 — Theming the chrome

The WebView covers everything except the system status bar at the very top of the screen. The visible color of that bar is the only practical reason to ever touch the Compose theme. It is driven by Material 3 dynamic color (on Android 12+) and falls back to the explicit palette in `ui/theme/Color.kt`.

```kotlin
val PrimaryLight   = Color(0xFFFF5722) // Deep Orange
val SecondaryLight = Color(0xFF009688) // Teal
val TertiaryLight  = Color(0xFFCDDC39) // Lime
```

To paint the status bar a specific hex, change `PrimaryLight` (and `PrimaryDark`) and set `dynamicColor = false` in `Theme.kt` to opt out of Material You. The web page itself sees nothing of this — color control inside the page is your CSS's job.

### System bars

The status bar is visible; the navigation bar is hidden and surfaces transiently on swipe. This is enforced inside `WebViewScreen.kt` via `WindowInsetsControllerCompat`. If your design wants both bars hidden (kiosk mode) or both shown, change the two lines marked `// System bars`.

---

## §10 — Build & distribute

### 10.1  A shareable debug APK

For internal testing — sideloading on your own devices or sending to a coworker:

```bash
./gradlew assembleDebug
# or on Windows
gradlew.bat assembleDebug
```

Output lands in `app/build/outputs/apk/debug/app-debug.apk`. Drop that file onto any Android device with "Install from unknown sources" enabled.

### 10.2  A release APK or AAB

For Play Store distribution you need a signing key and a release build.

1. **Build → Generate Signed Bundle / APK…**
2. Create or choose a keystore. **Back it up.** Losing it locks you out of updating your app on the Play Store permanently.
3. Choose **Android App Bundle (.aab)** for Play Store, **APK** for everything else.
4. Pick the `release` variant and finish.

### 10.3  Pre-flight checklist

- [ ] Set `applicationId` to a real reverse-DNS string ([§06.3](#06--make-it-yours-branding))
- [ ] Bump `versionCode` and `versionName` in `app/build.gradle.kts` for each release
- [ ] Remove or comment `WebView.setWebContentsDebuggingEnabled(true)` in `MainActivity.kt`
- [ ] Tighten `network_security_config.xml` — disable cleartext if your web app only needs HTTPS
- [ ] Provide a proper launcher icon, a feature graphic, and screenshots for the store listing

> **Lost keystore = dead app.** Google does not let you migrate a Play Store listing to a new signing key without enrolling in Play App Signing in advance. Treat your keystore file like a private SSH key.

---

## §11 — Troubleshooting

| Symptom                                                                            | Cause & fix                                                                                                                                              |
| ---------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `'gradlew.bat' is not recognized as an internal or external command`               | Your terminal is not Windows `cmd` — probably PowerShell or Git Bash. In PowerShell use `.\gradlew.bat`; in Git Bash use `./gradlew` (without `.bat`).   |
| Sync fails with "Toolchain JDK not found"                                          | Let the Foojay resolver fetch a JDK on first sync. If your network blocks Foojay, install JDK 17+ manually and point Studio at it under *Preferences → Build Tools → Gradle*. |
| WebView opens to a blank white page                                                | You haven't placed `index.html` at `app/src/main/res/assets/interface_here/`. See [§05](#05--drop-in-your-web-app).                                       |
| WebView opens to a `net::ERR_FAILED` page                                          | Same cause as above, plus check filename casing — the asset host is case-sensitive even on case-insensitive filesystems.                                  |
| `console.log` output never shows in Logcat                                         | Filter Logcat by tag `MakeShell_JS`. The default filter hides VERBOSE — switch the level to *Debug*.                                                      |
| Camera or mic permission dialog never appears                                      | You probably stripped the permission from `AndroidManifest.xml`. Add it back; the runtime prompt only fires for declared permissions.                     |
| Service worker doesn't register                                                    | Service workers require an HTTPS context (which the asset loader provides), but the SW script must live *inside* `interface_here/` on the same origin.    |
| `chrome://inspect` shows no devices                                                | Enable USB debugging on the phone, accept the "Allow debugging from this computer" prompt, and confirm the device is listed in `adb devices`.             |
| `com.example` `applicationId` rejected at Play upload                              | Google reserves `com.example.*`. Change `applicationId` in `app/build.gradle.kts` to your real reverse-DNS string before uploading.                       |

---

## §12 — Appendix & versions

### 12.1  Toolchain pinned in this template

| Component                | Version       |
| ------------------------ | ------------- |
| Android Gradle Plugin    | 9.2.1         |
| Gradle wrapper           | 9.4.1         |
| Kotlin                   | 2.2.10        |
| Jetpack Compose BOM      | 2024.09.00    |
| androidx.webkit          | 1.16.0        |
| androidx.activity.compose | 1.10.1       |

### 12.2  Files you will edit, in order of likelihood

1. `app/src/main/res/assets/interface_here/` — your entire web app
2. `app/src/main/res/values/strings.xml` — the launcher label
3. `app/src/main/res/mipmap-*/` — the app icon (via Asset Studio)
4. `app/build.gradle.kts` — `applicationId`, `versionCode`, `versionName`
5. `app/src/main/AndroidManifest.xml` — drop permissions you don't need
6. `app/src/main/java/.../MainActivity.kt` — change the URL or asset folder name
7. `app/src/main/java/.../ui/screens/WebViewScreen.kt` — extend the bridge or alter chrome

### 12.3  Files you should not need to edit

- Anything in `gradle/` — the wrapper is pinned and tested
- `build.gradle.kts` at the root — declares plugin coordinates only
- Test sources under `src/androidTest/` and `src/test/` — placeholders, untouched

---

> When in doubt, start with the smallest possible change, rebuild, and confirm. The shell is small enough that anything can be undone.
