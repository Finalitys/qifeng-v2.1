<div align="center">

<img src="docs/icon.svg" width="128" alt="Qifeng icon">

# Qifeng (启封)

### Tap an archive. It opens.

**Offline · No ads · Never looks at your files**

[![Download](https://img.shields.io/github/v/release/Finalitys/qifeng-v2.1?label=Download&color=D97757&style=for-the-badge)](https://github.com/Finalitys/qifeng-v2.1/releases/latest)

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Internet permission: none](https://img.shields.io/badge/Internet%20permission-none-2ea44f)
![Ads: none](https://img.shields.io/badge/Ads-none-2ea44f)
![Size 4 MB](https://img.shields.io/badge/Size-4%20MB-blue)
![License Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-lightgrey)
[![test](https://github.com/Finalitys/qifeng-v2.1/actions/workflows/test.yml/badge.svg)](https://github.com/Finalitys/qifeng-v2.1/actions/workflows/test.yml)

[简体中文](README.md) · **English**

</div>

---

## ✨ Why Qifeng

Many unzip apps want the internet, show ads and ask for a pile of permissions. Qifeng does one thing — **open archives** — quickly and safely.

<table>
<tr>
<td width="50%" valign="top">

### 📦 Opens almost anything
zip, 7z, **RAR4 / RAR5**, tar, gz, bz2, xz…<br>
Password-protected archives too, and Chinese file names don't turn into gibberish.

</td>
<td width="50%" valign="top">

### 🧩 Split archives just work
`part1.rar`, `7z.001`, `zip + z01`…<br>
Tap any part; extraction starts from the first one.

</td>
</tr>
<tr>
<td valign="top">

### 📚 Extract many at once
Select several archives and extract them together, each into its own folder.<br>
One broken archive doesn't stop the rest.

</td>
<td valign="top">

### 🏃 Keeps going in the background
Switch apps or lock the screen during a big job.<br>
See progress, or cancel, from the notification.

</td>
</tr>
<tr>
<td valign="top">

### 🗂️ A handy file manager
Copy, cut, rename, share, compress to zip or 7z.<br>
Photo and video thumbnails.

</td>
<td valign="top">

### ♻️ Undo deletes
Deleted items go to "Recently deleted"<br>
and can be restored for **30 days**.

</td>
</tr>
<tr>
<td valign="top">

### 💣 Zip-bomb protection
A 1 MB archive that expands to 1 GB? You'll be warned first.<br>
If storage runs low while extracting, Qifeng stops and cleans up.

</td>
<td valign="top">

### 🛡️ Malicious archive protection
Entries that try to escape the folder (`../`) are blocked.<br>
Symlink tricks are skipped.

</td>
</tr>
<tr>
<td valign="top">

### 💬 Chat & cloud-drive files
Files saved from WeChat, QQ, Telegram, X, WhatsApp… and downloaded by Baidu Netdisk, Quark and others —<br>
found automatically and sorted by type. You can also add folders yourself.

</td>
<td valign="top">

### 📂 Extract wherever you like
Next to the archive, to Download/启封, or any folder.<br>
Preview images and text inside an archive, or extract only the files you pick.

</td>
</tr>
<tr>
<td valign="top">

### 🧹 Free up space
Find the biggest files,<br>
and exact duplicates — keep one copy with a single tap.

</td>
<td valign="top">

### 🌗 Light / Dark · 5 languages
Follow the system or choose yourself.<br>
简体中文, 繁體中文, English, 日本語, 한국어.

</td>
</tr>
</table>

## 🔒 Privacy: your files stay yours

| | Qifeng |
|---|:---:|
| Internet permission | ❌ **None** (it couldn't upload anything even if it tried) |
| Ads | ❌ None |
| Analytics / data collection | ❌ None |
| Background auto-update | ❌ None |
| Crash log | Stays on the phone; only the code location of the error, no file names; at most 3 entries, deleted after 30 days, can be turned off |
| Source code | ✅ Right here |

> You can check the permission list in the APK yourself — there is **no network permission**. Qifeng only asks for:
> - **File access**: to open archives and manage files.
> - **Install APKs**: used when you open an APK.
> - **Foreground service, notifications, keep awake**: so big jobs keep going when you switch apps or lock the screen, with progress in the notification shade. Only used while working; file names are never shown in notifications.

## 📥 Install

1. Open the [Releases page](https://github.com/Finalitys/qifeng-v2.1/releases/latest) and download the latest `.apk`.
2. Open it to install. If your phone warns about "unknown sources", allow it as prompted.
3. The first time you open Files, allow "All files access" when asked so you can browse the whole phone.

## ❓ FAQ

<details>
<summary><b>Why "All files access"?</b></summary>
<br>
So Qifeng can open archives in any folder, extract next to them, and manage files. Qifeng has no internet permission, so even though it can see your files, it has no way to send them anywhere.
</details>

<details>
<summary><b>It says some parts of a split archive are missing.</b></summary>
<br>
Download every part, put them in the same folder, then tap any part in Qifeng's Files tab. Note: "Open with" from a chat app only passes along one part.
</details>

<details>
<summary><b>Why can't I see some files from WeChat / Telegram?</b></summary>
<br>
Since Android 11, apps can't read other apps' private folders. Qifeng only sees files saved to public locations — use "Save to phone" / "Download" in the chat app first. If an app saves somewhere Qifeng doesn't recognize, tap "＋ Add" on the Chat files or Cloud downloads page and pick the folder.
</details>

<details>
<summary><b>Can Qifeng open my cloud drive?</b></summary>
<br>
No — Qifeng is offline by design. Download the files in the cloud-drive app first; they'll then show up under Cloud downloads.
</details>

<details>
<summary><b>Which formats are supported?</b></summary>
<br>
Extract: zip, 7z, rar (RAR4 / RAR5), tar, tar.gz / tgz, tar.bz2, tar.xz, gz, bz2, xz, and their split versions.<br>
Compress: zip (optional AES-256 password), 7z.
</details>

## 🛠️ Build it yourself

You need JDK 17+, the Android SDK (compileSdk 37) and NDK r30.

```bash
./gradlew assembleOssDebug
```

The APK ends up in `app/build/outputs/apk/oss/debug/`.

Run the tests (extract, compress, storage cleanup, chat files, crash log, translations):

```bash
./gradlew testOssDebugUnitTest
```

GitHub runs these tests automatically on every push.

## 📄 License

- Qifeng's own code: [Apache License 2.0](LICENSE)
- `third_party/unrar` is RarLab's UnRAR source, **not an open-source license**: it may only be used to extract RAR, not to create a RAR compressor. See [NOTICE](NOTICE).
