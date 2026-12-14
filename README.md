# 启封

一个**不联网**的安卓解压 App：压缩包，一点就开。

## 能做什么

- **解压**：zip、7z、RAR（RAR4 / RAR5）、tar、gz、bz2、xz 等，支持带密码的压缩包
- **分卷**：`.part1.rar`、`.7z.001`、`.zip + .z01` 等，点哪一卷都能从头解
- **压缩**：把文件打包成 zip，可以设密码（AES-256）
- **文件管理**：复制、剪切、重命名、分享，图片和视频显示缩略图
- **最近删除**：删掉的东西保留 30 天，随时恢复
- **安全保护**：
  - 解压前检查大小，提醒「压缩炸弹」和空间不够
  - 解压中空间快满时自动停下
  - 挡住把文件写到别的文件夹（`../`）和快捷方式陷阱

## 隐私

启封**没有联网权限**，你的文件不会离开手机。没有广告，没有统计，也不会自动更新。

## 下载

在本仓库的 [Releases](../../releases) 页面下载 APK。需要 Android 8.0 及以上。

## 自己编译

需要 JDK 17+、Android SDK（compileSdk 37）、NDK r30。

```
./gradlew assembleOssDebug
```

装好的 APK 在 `app/build/outputs/apk/oss/debug/`。

## 许可

- 本项目自己的代码：[Apache License 2.0](LICENSE)
- `third_party/unrar` 是 RarLab 的 UnRAR 源码，**不是开源许可**：只能用来解压 RAR，不能用来做 RAR 压缩软件。详见 [NOTICE](NOTICE)。
