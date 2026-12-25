<div align="center">

<img src="docs/icon.svg" width="128" alt="启封图标">

# 启封

### 压缩包，一点就开。

**不联网 · 没广告 · 不偷看你的文件**

[![下载](https://img.shields.io/github/v/release/Finalitys/qifeng-v2.1?label=%E4%B8%8B%E8%BD%BD&color=D97757&style=for-the-badge)](https://github.com/Finalitys/qifeng-v2.1/releases/latest)

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![联网权限：无](https://img.shields.io/badge/%E8%81%94%E7%BD%91%E6%9D%83%E9%99%90-%E6%97%A0-2ea44f)
![广告：无](https://img.shields.io/badge/%E5%B9%BF%E5%91%8A-%E6%97%A0-2ea44f)
![体积 4 MB](https://img.shields.io/badge/%E4%BD%93%E7%A7%AF-4%20MB-blue)
![开源 Apache-2.0](https://img.shields.io/badge/%E5%BC%80%E6%BA%90-Apache--2.0-lightgrey)
[![测试](https://github.com/Finalitys/qifeng-v2.1/actions/workflows/test.yml/badge.svg)](https://github.com/Finalitys/qifeng-v2.1/actions/workflows/test.yml)

**简体中文** · [English](README.en.md)

</div>

---

## ✨ 为什么用启封

很多解压软件要联网、弹广告、要一堆权限。启封只做一件事：**把压缩包打开**，而且做得又快又安心。

<table>
<tr>
<td width="50%" valign="top">

### 📦 什么都能解
zip、7z、**RAR4 / RAR5**、tar、gz、bz2、xz……<br>
带密码的也行，中文文件名不乱码。

</td>
<td width="50%" valign="top">

### 🧩 分卷不头疼
`part1.rar`、`7z.001`、`zip + z01`……<br>
点哪一卷都行，自动从第一卷开始解。

</td>
</tr>
<tr>
<td valign="top">

### 📚 一次解一堆
勾选好几个压缩包一起解，各放各的文件夹。<br>
有一个坏了也不影响别的。

</td>
<td valign="top">

### 🏃 切出去也不断
解大文件时去聊天、锁屏都行，<br>
通知栏能看进度，也能取消。

</td>
</tr>
<tr>
<td valign="top">

### 🗂️ 顺手的文件管理
复制、剪切、重命名、分享、打包成 zip 或 7z。<br>
照片和视频直接显示缩略图。

</td>
<td valign="top">

### ♻️ 删错了能找回
删掉的东西先进「最近删除」，<br>
**30 天内**随时恢复。

</td>
</tr>
<tr>
<td valign="top">

### 💣 防压缩炸弹
1 MB 的包解出 1 GB？启封会先提醒你。<br>
解压中空间快满，自动停下、清理干净。

</td>
<td valign="top">

### 🛡️ 防恶意压缩包
想偷偷写到别的文件夹（`../`）？挡住。<br>
藏快捷方式陷阱？直接跳过。

</td>
</tr>
<tr>
<td valign="top">

### 💬 聊天和网盘文件
微信、QQ、Telegram、X 存的，百度网盘、夸克下载的，<br>
自动找出来按类型分好，压缩包点开就解。

</td>
<td valign="top">

### 📂 想解到哪就解到哪
解压到压缩包旁边、Download/启封，或者任意文件夹。<br>
压缩包里的图片、文字不解压也能先看，还能只解压勾选的。

</td>
</tr>
<tr>
<td valign="top">

### 🧹 整理空间
找出最占地方的大文件，<br>
找出内容完全一样的重复文件，一键只留一份。

</td>
<td valign="top">

### 🌗 浅色 / 深色 · 5 种语言
跟随系统或手动切换。<br>
简体中文、繁體中文、English、日本語、한국어。

</td>
</tr>
</table>

## 🔒 隐私：你的文件只属于你

| | 启封 |
|---|:---:|
| 联网权限 | ❌ **没有**（想传都传不出去） |
| 广告 | ❌ 没有 |
| 统计、收集数据 | ❌ 没有 |
| 后台自动更新 | ❌ 没有 |
| 闪退记录 | 只存在手机里，只记出错的代码位置，不含文件名；最多 3 条、30 天自动删，可关闭 |
| 代码公开可查 | ✅ 就在这里 |

> 安装包里的权限清单可以自己查，**没有网络权限**。启封只申请了：
> - **读写文件**：打开压缩包、管理文件。
> - **安装 APK**：点开 APK 时用。
> - **前台服务、通知、防止休眠**：解压大文件时切出去或锁屏也不断，通知栏显示进度。只在干活时用，通知里不显示文件名。

## 📥 安装

1. 打开 [Releases 页面](https://github.com/Finalitys/qifeng-v2.1/releases/latest)，下载最新的 `.apk`。
2. 点开安装。手机提示「未知来源」时，按提示允许一下。
3. 第一次进「文件管理」时，按提示开启「所有文件访问权限」，就能浏览整个手机了。

## ❓ 常见问题

<details>
<summary><b>为什么要「所有文件访问权限」？</b></summary>
<br>
为了能在任意文件夹里打开压缩包、解压到压缩包旁边，以及管理文件。启封没有联网权限，所以即使能看到所有文件，也没办法把它们传出去。
</details>

<details>
<summary><b>分卷压缩包提示「分卷不全」怎么办？</b></summary>
<br>
把所有分卷都下载完整，放在同一个文件夹里，再在启封的「文件管理」里点其中任意一卷。注意：从微信、QQ 里用「其他应用打开」只会传过来一卷。
</details>

<details>
<summary><b>「社交文件」里为什么看不到微信 / QQ 的某些文件？</b></summary>
<br>
安卓 11 起，系统不允许别的 App 读取微信、QQ 自己的文件夹。启封只能看到它们放在公共位置的文件：在微信 / QQ 里打开文件 → 右上角「…」→「保存到手机」，图片视频长按「保存」，之后就能在启封里看到了。
</details>

<details>
<summary><b>微信、QQ、网盘里认不出来的文件夹怎么办？</b></summary>
<br>
在「位置 → 社交文件 / 网盘下载」里点「＋ 添加」，选那个 App 存文件的文件夹就行。
</details>

<details>
<summary><b>解压出来的文件在哪？</b></summary>
<br>
默认在 <code>Download/启封</code>；在文件管理里打开的压缩包，还可以选「解压到当前文件夹」，也可以点「解压到其他位置…」自己选。
</details>

<details>
<summary><b>支持哪些格式？</b></summary>
<br>
解压：zip、7z、rar（RAR4 / RAR5）、tar、tar.gz / tgz、tar.bz2、tar.xz、gz、bz2、xz，以及它们的分卷。<br>
压缩：zip（可设 AES-256 密码）、7z。
</details>

## 🛠️ 自己编译

需要 JDK 17+、Android SDK（compileSdk 37）、NDK r30。

```bash
./gradlew assembleOssDebug
```

装好的 APK 在 `app/build/outputs/apk/oss/debug/`。

跑测试（解压、压缩、整理空间、社交文件、闪退记录、翻译）：

```bash
./gradlew testOssDebugUnitTest
```

每次推送代码，GitHub 会自动跑一遍这些测试。

## 📄 许可

- 启封自己的代码：[Apache License 2.0](LICENSE)
- `third_party/unrar` 是 RarLab 的 UnRAR 源码，**不是开源许可**：只能用来解压 RAR，不能用来做 RAR 压缩软件。详见 [NOTICE](NOTICE)。
