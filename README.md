<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="112" height="112" alt="Iris Gallery" style="border-radius: 24px;" />
</p>

<h1 align="center">Iris Gallery</h1>

<p align="center">
  A local Android gallery with optional WebDAV and S3 photo backup, built with Jetpack Compose and Material 3.
</p>

<p align="center">
  <a href="https://github.com/MohamadOday/iris-gallery/releases/latest"><img src="https://img.shields.io/github/v/release/MohamadOday/iris-gallery?label=GitHub%20Release&color=blue" alt="Latest Release" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MohamadOday/iris-gallery"><img src="https://img.shields.io/badge/Obtainium-Add%20App-4080FF?logo=android&logoColor=white" alt="Add to Obtainium" /></a>
  <a href="https://f-droid.org/packages/com.iris.gallery/"><img src="https://img.shields.io/badge/F--Droid-Available-3DDC84?logo=f-droid&logoColor=white" alt="F-Droid" /></a>
  <a href="https://apt.izzysoft.de/fdroid/index/apk/com.iris.gallery"><img src="https://img.shields.io/badge/IzzyOnDroid-Repository-009688?logo=f-droid&logoColor=white" alt="IzzyOnDroid" /></a>
 <a href="https://github.com/MohamadOday/iris-gallery/stargazers"><img src="https://img.shields.io/github/stars/MohamadOday/iris-gallery?style=flat&color=gold" alt="Stars" /></a>
 <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-green.svg" alt="Android 8.0+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-orange.svg" alt="License" /></a>
</p>

---

> [!CAUTION]
> **Dev Notice**
> 
> We do not welcome contributions, collaboration, or support from individuals, companies, or organizations that justify, stand , defend or participate with/in Israeli war crimes, illegal settlement expansion, interventions , actions , or apartheid . 
> 
> Stand for justice, or do not stand with this project.

---

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_photos_timeline.png" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_albums_grid.png" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_photo_viewer.png" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_photo_editor.png" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8_app_lock.png" width="18%" />
</p>

Iris Gallery works offline for local viewing and editing. This build also supports manual photo backup to a server you choose.

## Download & Installation

### 1. Obtainium (Recommended for Auto-Updates)
Track and install updates directly from GitHub Releases:
- **One-Click Add**: Click the badge below to add Iris Gallery directly into Obtainium:
  <p align="left">
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MohamadOday/iris-gallery"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="52" /></a>
  </p>
- **Manual Setup**: Open **Obtainium** → **Add App** → Paste `https://github.com/MohamadOday/iris-gallery` → Click **Add**.

### 2. GitHub Releases
Download the signed APK directly from the [Releases](https://github.com/MohamadOday/iris-gallery/releases/latest) page.

### 3. F-Droid & IzzyOnDroid
- **F-Droid**: Available on [F-Droid](https://f-droid.org/packages/com.iris.gallery/).
- **IzzyOnDroid**: Available via the [IzzyOnDroid F-Droid repository](https://apt.izzysoft.de/fdroid/index/apk/com.iris.gallery).

### Verifying APK Authenticity

APKs published via **GitHub Releases**, **Obtainium**, and **IzzyOnDroid** are signed with the developer release certificate below (official F-Droid builds are signed by F-Droid):

```text
Signing certificate SHA-256:
90:EF:CB:06:86:7F:89:A5:D7:1B:5A:5D:5A:E6:8F:1A:1D:F1:C9:52:D9:03:65:34:80:FF:96:C1:7F:45:AF:D2
```

#### Verify with AppVerifier
Copy and paste this block directly into [AppVerifier](https://github.com/soupslurpr/AppVerifier) to verify an installed or downloaded APK:

```text
com.iris.gallery
90:EF:CB:06:86:7F:89:A5:D7:1B:5A:5D:5A:E6:8F:1A:1D:F1:C9:52:D9:03:65:34:80:FF:96:C1:7F:45:AF:D2
```

---

## Highlights

- **Optional cloud photo backup** supports WebDAV and S3-compatible storage, including existing Dav_album libraries.
- **Live Media Sync**: Automatic real-time timeline detection for new camera photos and downloads without needing app restarts.
- **Fluid Grid & Pinch Resize**: Smoothly resize the photos grid (2–6 columns) and albums grid (1–4 columns) with responsive pinch gestures.
- **Built-in Photo Editor**: Crop with aspect presets, rotate, flip, adjustments (Brightness, Contrast, Saturation, Warmth), freehand blur/pixelate brushes, resize, and external editor integration (Snapseed, Lightroom, ImageToolbox).
- **High-Res Viewer & EXIF/GPS Inspector**: Hardware canvas rendering with multi-level zoom (up to 7×), detailed camera metadata (ISO, aperture, shutter speed, focal length), and one-tap map location launcher.
- **Media3 Video Player**: Powered by ExoPlayer with sensor-aware hardware rotation, gesture seeking, auto-play, and mute controls.
- **App Lock & Private Vault**: Protect the entire app or media picker with a custom PIN and biometric fingerprint unlock, plus a dedicated encrypted vault for sensitive media.
- **Safe 30-Day Trash**: Move deleted items to the trash with easy restoration or one-tap permanent purge.
- **Album Management**: Create custom albums, move/copy media between folders, customize album covers, pin favorites, and sort by name, date, or count.
- **Duplicate & Similar Photo Finder**: Scan and clean up redundant media to reclaim device storage.
- **Smart Media Categorization**: Dedicated filters for RAW photos, animated GIFs, Motion Photos, Panoramas, and Screenshots.
- **Home Screen Photo Widget**: Customizable home screen widget with automatic memory rotation.
- **Multilingual Support**: Fully localized in 13+ languages with in-app language switcher.
- **Deep Customization**: Material You dynamic theming, pure AMOLED dark mode, adjustable corner rounding, startup tab selection, and thumbnail grid density sliders.

## Building

### Requirements
- Android SDK 35+ / Build-Tools 36.0.0+
- JDK 17+

### Build from source

```bash
git clone https://github.com/MohamadOday/iris-gallery.git
cd iris-gallery

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease
```

The APK will be generated under `app/build/outputs/apk/`.

## Cloud photo backup

Open **Settings → Storage & Reset → Cloud photo backup**. To access a Dav_album library, enter the same WebDAV base URL and credentials or S3 endpoint, bucket, region and keys. S3 also accepts a session token and supports both path-style and virtual-hosted buckets. Leave `MyPhotos` out of the base URL.

**Save and view photos** lists the remote library. Tap a preview to see the original and download one photo, or use **Download all**. Restored images appear in the Android gallery under `Pictures/Iris Cloud`. Iris reads original files from `MyPhotos/<milliseconds>_<filename>` and optional JPEG previews from `MyPhotos/.thumbs/<same name>`. If a thumbnail is missing, the preview uses the original. This can increase data usage.

**Back up** uploads visible JPEG, PNG, WebP, GIF, HEIC, HEIF, AVIF and BMP photos, with their available metadata. It excludes videos, private vault items, trash, hidden files and excluded folders. Matching files may be downloaded for comparison. Keep the screen open during transfers. A later run skips matching copies. Deletions are never propagated. Settings JSON and encrypted vault backups remain separate.

### Keep photos visible after removing local originals

Iris keeps a small JPEG preview and album metadata in private app storage for every successful photo backup. The original appears once in the gallery while it is on the device. If the original disappears, its preview takes its place in the timeline and album, marked with a cloud icon. Previews work offline and survive clearing the regular cache. Open a preview and tap **Download original** to save a full copy again.

Use **Free space** in Cloud photo backup for the backed-up photos, or open a backed-up photo and choose **Remove local original** from the menu. Iris downloads each cloud file to verify its content against the local file and backup record, and checks that the preview can be read. This consumes data. If any check fails, removal stops. Confirmed removal bypasses the trash and leaves the cloud copy intact.

For earlier Dav_album uploads, use **Sync previews** to bring the remote library into the main gallery without saving full copies. Files without local album metadata appear in **Iris Cloud**. Switching accounts hides the previous account’s previews. Clearing app data or uninstalling removes offline previews from this device.

## Privacy

This build requests Internet access for cloud backup. Transfers are initiated by the user. Use HTTPS whenever possible. HTTP requires explicit opt-in and sends photos and credentials without transport encryption. The saved account is encrypted using Android Keystore and excluded from Android backup and settings exports. Use the connection settings to forget it.

## License

```
Copyright 2026 Mohamad Oday

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
