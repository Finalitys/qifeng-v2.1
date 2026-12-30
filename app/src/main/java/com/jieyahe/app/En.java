package com.jieyahe.app;

import java.util.Map;

/** 英文翻译：中文原句 → 英文。拼接的片段按片段翻译，所以前后空格要保留。 */
final class En {

    private En() {}

    static void fill(Map<String, String> m) {
        // 排序、分类
        m.put("默认", "Default");
        m.put("名称", "Name");
        m.put("日期", "Date");
        m.put("类型", "Type");
        m.put("大小", "Size");
        m.put("最新", "Newest");
        m.put("最大", "Largest");
        m.put("微信", "WeChat");
        m.put("全部", "All");
        m.put("文档", "Docs");
        m.put("图片", "Images");
        m.put("视频", "Videos");
        m.put("压缩包", "Archives");
        m.put("安装包", "APKs");
        m.put("其他", "Other");
        m.put("微信下载", "WeChat downloads");
        m.put("微信图片", "WeChat images");
        m.put("微信视频", "WeChat videos");
        m.put("微信文档", "WeChat documents");
        m.put("旧版微信下载", "Old WeChat downloads");
        m.put("旧版微信图片", "Old WeChat images");
        m.put("微信内部文件", "WeChat internal files");
        m.put("QQ 下载", "QQ downloads");
        m.put("QQ 图片", "QQ images");
        m.put("QQ 视频", "QQ videos");
        m.put("旧版 QQ 接收", "Old QQ received files");
        m.put("旧版 QQ 图片", "Old QQ images");
        m.put("QQ 内部文件", "QQ internal files");

        // 权限
        m.put("已解出", "Extracted");
        m.put("开启「所有文件访问权限」", "Turn on \"All files access\"");
        m.put("开启后，启封才能打开「下载」「相册」「内部存储」里的文件，并在里面压缩、复制、移动。\n\n启封没有联网权限，文件只在你的手机上处理，不会传到任何地方。",
                "With it, Qifeng can open files in Downloads, Photos and internal storage, and compress, copy or move them there.\n\nQifeng has no internet permission. Your files are processed only on your phone and never leave it.");
        m.put("去开启", "Turn on");
        m.put("以后再说", "Later");
        m.put("请在系统设置 → 应用 → 启封里开启「所有文件访问权限」", "Go to Settings → Apps → Qifeng and turn on \"All files access\"");
        m.put("需要存储权限", "Storage permission needed");
        m.put("解压和管理文件要用到手机存储，需要你允许存储权限。", "Qifeng needs storage permission to extract and manage files.");
        m.put("手机上找不到文件选择器", "No file picker found on this phone");
        m.put("照片已存到「", "Photo saved to \"");
        m.put("」", "\"");
        m.put("「", "\"");
        m.put("」。", "\".");
        m.put("」？", "\"?");
        m.put("」的了", "\" here");
        m.put("？", "?");
        m.put("（", " (");
        m.put("）", ")");
        m.put("）。", ").");
        m.put("、", ", ");
        m.put("：", ": ");

        // 打开、解压
        m.put("正在忙，等一下再打开", "Busy, try again in a moment");
        m.put("正在读取…", "Reading…");
        m.put("读不到这个文件", "Can't read this file");
        m.put("打不开这个文件", "Can't open this file");
        m.put("文件", "File");
        m.put("这不是能解开的压缩包。\n目前支持：zip、7z、rar、tar、gz、bz2、xz。", "This isn't an archive Qifeng can open.\nSupported: zip, 7z, rar, tar, gz, bz2, xz.");
        m.put("打不开这个压缩包", "Can't open this archive");
        m.put("没法保存", "Can't save");
        m.put("建不了文件夹「", "Can't create folder \"");
        m.put("手机空间不够", "Not enough storage");
        m.put("解压后大约要 ", "Extracting needs about ");
        m.put("，手机只剩 ", ", but only ");
        m.put(" 可用（还要给系统留一点）。\n\n先清理一些空间再解压。", " is free (some must be left for the system).\n\nFree up some space first.");
        m.put("这个压缩包大小有点离谱", "This archive's size looks suspicious");
        m.put("它只有 ", "It's only ");
        m.put("，解压后却有 ", ", but extracts to ");
        m.put("，是原来的 ", " — ");
        m.put(" 倍。\n\n正常文件很少能压缩到这种程度，它可能是故意撑爆手机存储的「压缩炸弹」。",
                " times larger.\n\nNormal files rarely compress this much. It may be a \"zip bomb\" made to fill up your storage.");
        m.put("\n\n如果你确定来源可信，可以继续。解压中空间快满时，启封会自动停下。",
                "\n\nIf you trust where it came from, you can continue. Qifeng stops automatically if storage runs low.");
        m.put("取消", "Cancel");
        m.put("仍然解压", "Extract anyway");
        m.put("正在解压…", "Extracting…");
        m.put("建不了文件夹：", "Can't create folder: ");
        m.put("解压好了，共 ", "Done, ");
        m.put(" 个文件", " files");
        m.put("空间快满了，已经停下", "Storage almost full, stopped");
        m.put("手机剩余空间已经不到 ", "Free space dropped below ");
        m.put("。为了不把手机塞满，启封停止了解压，并删掉了已经解出来的部分，空间已经还给你。",
                ". To avoid filling up your phone, Qifeng stopped and deleted what it had extracted, so the space is back.");
        m.put("\n\n实际解出来的比压缩包自己声称的还大，这个压缩包很可疑，建议删掉。",
                "\n\nIt produced more data than it claimed to contain. This archive is suspicious; consider deleting it.");
        m.put("已取消", "Cancelled");
        m.put("没能全部解压", "Couldn't extract everything");
        m.put("\n\n已经解出来的文件保留着。", "\n\nFiles extracted so far were kept.");
        m.put("看看已解出的", "View extracted");
        m.put("好", "OK");
        m.put("解压失败", "Extraction failed");
        m.put("我的文件夹", "My folder");
        m.put("输入密码", "Enter password");
        m.put("密码不对，再试一次", "Wrong password, try again");
        m.put("这个压缩包有密码", "This archive is password-protected");
        m.put("确定", "OK");

        // 首页
        m.put("启封", "Qifeng");
        m.put("压缩包，一点就开", "Archives, opened in one tap");
        m.put("选择压缩包", "Choose an archive");
        m.put("从手机文件里挑一个", "Pick one from your phone");
        m.put("文件管理", "Files");
        m.put("‹ 右滑也能进", "‹ or swipe right");
        m.put("位置", "Places");
        m.put("左滑也能进 ›", "or swipe left ›");
        m.put("支持 zip、7z、rar、tar、gz、bz2、xz。在微信、QQ 里收到压缩包，点「用其他应用打开」→ 选「启封」也能直接解压。",
                "Supports zip, 7z, rar, tar, gz, bz2, xz. Got an archive in WeChat or QQ? Tap \"Open with other app\" → Qifeng.");
        m.put("已解压", "Extracted");
        m.put("还没有解压过东西。\n解压出来的文件都放在手机的 Download/启封 文件夹里。", "Nothing extracted yet.\nExtracted files go to Download/启封 on your phone.");
        m.put(" 项", " items");

        // 位置
        m.put("浏览", "Browse");
        m.put("选一个地方打开，可以解压、压缩、整理文件", "Open a place to extract, compress or organize files");
        m.put("Download/启封 · 解压出来的都在这", "Download/启封 · everything you extract");
        m.put("相册", "Photos");
        m.put("相机拍的照片和视频", "Photos and videos from the camera");
        m.put("下载", "Downloads");
        m.put("浏览器、App 下载的文件", "Files downloaded by browsers and apps");
        m.put("已用 ", "Used ");
        m.put("，共 ", " of ");
        m.put("手机内部存储", "Internal storage");
        m.put("内部存储", "Internal storage");
        m.put("社交文件", "Chat files");
        m.put("微信、QQ 存到手机的文件 · 按类型整理、清理", "Files from WeChat and QQ · sort and clean up");
        m.put("最近删除", "Recently deleted");
        m.put("删掉的东西会在这里放 30 天", "Deleted items stay here for 30 days");
        m.put(" 项 · 30 天后自动彻底删除", " items · permanently deleted after 30 days");
        m.put("🔒 启封不联网，文件只在你的手机上处理", "🔒 Qifeng works offline. Files never leave your phone");
        m.put("还没开启「所有文件访问权限」", "\"All files access\" is off");
        m.put("开启后才能打开「下载」「相册」「内部存储」。启封没有联网权限，文件不会离开手机。",
                "Turn it on to open Downloads, Photos and internal storage. Qifeng has no internet permission, so files never leave your phone.");

        // 文件管理
        m.put("全选", "Select all");
        m.put("完成", "Done");
        m.put("压缩管理", "Archive manager");
        m.put("还没开启「所有文件访问权限」，这里可能看不全。点这里去开启 ›", "\"All files access\" is off, so some files may be missing. Tap to turn it on ›");
        m.put("这个文件夹打不开\n（系统不让访问，或者没有权限）", "Can't open this folder\n(blocked by the system, or no permission)");
        m.put("空文件夹\n点右下角 ＋ 可以新建或导入", "Empty folder\nTap ＋ to create or import");
        m.put("搜索这个文件夹", "Search this folder");
        m.put("选择项目", "Select items");
        m.put("已选 ", "Selected ");
        m.put("压缩", "Compress");
        m.put("复制", "Copy");
        m.put("剪切", "Cut");
        m.put("分享", "Share");
        m.put("删除", "Delete");
        m.put("解压", "Extract");
        m.put("重命名", "Rename");
        m.put("属性", "Info");
        m.put("新建", "New");
        m.put("粘贴", "Paste");
        m.put("粘贴（", "Paste (");
        m.put(" 项）", " items)");
        m.put("文件夹", "Folder");
        m.put("相机", "Camera");
        m.put("先在 ⋮ 菜单里点「复制」或「剪切」", "First tap Copy or Cut in the ⋮ menu");
        m.put("已剪切 ", "Cut ");
        m.put("已复制 ", "Copied ");
        m.put(" 项，到要放的文件夹点 ＋ → 粘贴", " items. Go to the target folder and tap ＋ → Paste");
        m.put("要粘贴的文件已经不在了", "The files to paste are gone");
        m.put("不能这样粘贴", "Can't paste here");
        m.put("不能把文件夹「", "Can't put folder \"");
        m.put("」放进它自己里面。", "\" inside itself.");
        m.put("正在移动…", "Moving…");
        m.put("正在复制…", "Copying…");
        m.put("已处理", "Processed");
        m.put("移动失败", "Move failed");
        m.put("复制失败", "Copy failed");
        m.put("移动好了", "Moved");
        m.put("复制好了", "Copied");
        m.put("压缩包名字", "Archive name");
        m.put("密码（不填就不加密）", "Password (leave empty for none)");
        m.put("会压缩成 zip，电脑和手机都能打开。设了密码就用 AES-256 加密，WinRAR、7-Zip 都能解。",
                "Creates a zip that opens on phones and computers. With a password it uses AES-256, which WinRAR and 7-Zip can open.");
        m.put("压缩「", "Compress \"");
        m.put("压缩 ", "Compress ");
        m.put("正在压缩…", "Compressing…");
        m.put("已压缩", "Compressed");
        m.put("压缩失败", "Compression failed");
        m.put("压缩好了：", "Compressed: ");
        m.put("新名字", "New name");
        m.put("名字里不能有 /", "Names can't contain /");
        m.put("这里已经有叫「", "There's already \"");
        m.put("改名失败", "Rename failed");
        m.put("改名失败，可能需要开启所有文件访问权限", "Rename failed. You may need to turn on \"All files access\"");
        m.put("文件夹名字", "Folder name");
        m.put("新建文件夹", "New folder");
        m.put("建不了文件夹", "Can't create folder");
        m.put("建不了文件夹，可能需要开启所有文件访问权限", "Can't create folder. You may need to turn on \"All files access\"");
        m.put("手机上找不到相册", "No gallery app found");
        m.put("正在导入…", "Importing…");
        m.put("已导入", "Imported");
        m.put("导入失败", "Import failed");
        m.put("读不到文件", "Can't read the file");
        m.put("导入了 ", "Imported ");
        m.put("手机上找不到相机", "No camera app found");
        m.put("打不开相机：", "Can't open the camera: ");
        m.put("正在计算…", "Calculating…");
        m.put("类型：", "Type: ");
        m.put("位置：", "Location: ");
        m.put("大小：", "Size: ");
        m.put(" 字节）", " bytes)");
        m.put("包含：", "Contains: ");
        m.put(" 个文件，", " files, ");
        m.put(" 个文件夹\n", " folders\n");
        m.put("修改时间：", "Modified: ");
        m.put("yyyy年M月d日 HH:mm", "yyyy-MM-dd HH:mm");
        m.put("压缩包（", "Archive (");
        m.put(" 文件", " file");
        m.put("文件夹不能直接分享，可以先压缩再分享", "Folders can't be shared directly. Compress them first");
        m.put("分享到", "Share to");
        m.put("分享失败：", "Share failed: ");
        m.put("里面包含「最近删除」本身，所以会直接彻底删除，找不回来。", "This includes \"Recently deleted\" itself, so it will be permanently deleted and can't be recovered.");
        m.put("会先放进「最近删除」，30 天内可以恢复。\n（在「位置」页最下面）", "It goes to \"Recently deleted\" first and can be restored within 30 days.\n(At the bottom of the Places page)");
        m.put("彻底删除", "Delete permanently");
        m.put("正在删除…", "Deleting…");
        m.put("有些没删掉（可能没有权限）", "Some items weren't deleted (maybe no permission)");
        m.put("已移到「最近删除」", "Moved to \"Recently deleted\"");

        // 社交文件
        m.put("微信、QQ 存到手机里的文件", "Files WeChat and QQ saved to your phone");
        m.put("清理", "Clean up");
        m.put("正在查找", "Looking for ");
        m.put("的文件…", " files…");
        m.put("没找到", "No ");
        m.put("存到手机的文件", " files found on this phone");
        m.put("的文件夹里是空的", " folders are empty");
        m.put("共 ", "");
        m.put(" 个文件 · ", " files · ");
        m.put("（太多了，只显示前 ", " (too many, showing the first ");
        m.put(" 个）", ")");
        m.put("只显示存到公共位置的文件 · 来自：", "Only files in public folders · from: ");
        m.put("在微信里打开文件 → 右上角「…」→「保存到手机」或「用其他应用打开」。\n图片、视频：长按 →「保存」。",
                "In WeChat, open the file → \"…\" at the top right → \"Save to phone\" or \"Open with other app\".\nPhotos and videos: long-press → \"Save\".");
        m.put("在 QQ 里打开文件 → 右上角「…」→「保存到手机」或「另存为」。\n图片、视频：长按 →「保存」。",
                "In QQ, open the file → \"…\" at the top right → \"Save to phone\" or \"Save as\".\nPhotos and videos: long-press → \"Save\".");
        m.put("启封只能看到", "Qifeng can only see ");
        m.put("放在公共位置的文件。\n\n", " files saved to public folders.\n\n");
        m.put("怎么把文件放出来：\n", "How to save files out:\n");
        m.put("\n（不同版本按钮名字可能略有不同）\n\n", "\n(Button names may differ between versions)\n\n");
        m.put("为什么：安卓 11 起，系统不允许别的 App 读取", "Why: since Android 11, the system doesn't let other apps read ");
        m.put("自己的文件夹，没保存出来的文件这里看不到。", "'s private folders, so files that weren't saved out don't show here.");
        m.put("这个文件已经不在了", "This file no longer exists");
        m.put("打开所在文件夹", "Show in folder");
        m.put("回到刚才的列表", "Back to the list");
        m.put("3 个月前的", "Older than 3 months");
        m.put("半年前的", "Older than 6 months");
        m.put("1 年前的", "Older than 1 year");
        m.put("没有", "none");
        m.put(" 个，", " files, ");
        m.put("里的旧文件", ": clean up old files");
        m.put("没有这么旧的文件", "No files that old");

        // 最近删除
        m.put("30 天后自动彻底删除", "Permanently deleted after 30 days");
        m.put("全部清空", "Empty all");
        m.put("彻底删除全部 ", "Permanently delete all ");
        m.put(" 项？", " items?");
        m.put("彻底删除后就找不回来了。", "This can't be undone.");
        m.put("正在清空…", "Emptying…");
        m.put("这里是空的\n删掉的东西会在这里放 30 天，可以随时恢复", "Nothing here\nDeleted items stay here for 30 days and can be restored anytime");
        m.put("剩 ", "");
        m.put(" 天 · 来自 ", " days left · from ");
        m.put("恢复", "Restore");
        m.put("正在恢复…", "Restoring…");
        m.put("已恢复到「", "Restored to \"");
        m.put("恢复失败", "Restore failed");
        m.put("彻底删除「", "Permanently delete \"");

        // 压缩包页面
        m.put(" · 解压后约 ", " · about ");
        m.put(" · 🔒 有密码", " · 🔒 password");
        m.put("⚠ 手机空间不够：解压后要 ", "⚠ Not enough storage: needs ");
        m.put("，只剩 ", ", only ");
        m.put("⚠ 解压后是压缩包的 ", "⚠ Extracts to ");
        m.put(" 倍，大小有点离谱，可能是「压缩炸弹」", "× its size. This looks like a \"zip bomb\"");
        m.put("压缩包里是空的", "The archive is empty");
        m.put("当前文件夹：", "Current folder: ");
        m.put("解压到当前文件夹", "Extract here");
        m.put("解压到 Download/启封", "Extract to Download/启封");
        m.put("手机上没有能打开这种文件的应用", "No app on this phone can open this file");
        m.put("打不开：", "Can't open: ");
        m.put("允许启封安装应用", "Allow Qifeng to install apps");
        m.put("要在启封里点安装包直接安装，需要在系统设置里打开「允许安装未知应用」。\n\n打开后回来再点一次「",
                "To install APKs from Qifeng, turn on \"Install unknown apps\" in system settings.\n\nThen come back and tap \"");
        m.put("」就行。只安装你信得过的安装包。", "\" again. Only install APKs you trust.");
        m.put("去设置", "Settings");
        m.put("请在系统设置 → 应用 → 启封里打开「安装未知应用」", "Go to Settings → Apps → Qifeng and turn on \"Install unknown apps\"");
        m.put("打不开系统安装器：", "Can't open the system installer: ");
        m.put("正在取消…", "Cancelling…");
        m.put("内部存储/", "Internal storage/");
        m.put("今天 ", "Today ");
        m.put("昨天 ", "Yesterday ");

        // 出错信息
        m.put("手机内存不够，解不开这个压缩包（它可能用了特别大的压缩字典）。", "Not enough memory to open this archive (it may use a very large dictionary).");
        m.put("手机存储空间不够了，清理一些再试。", "Storage is full. Free up some space and try again.");
        m.put("没有权限写入文件夹。", "No permission to write to the folder.");
        m.put("压缩包可能没下载完，或者已经损坏，请重新下载再试。\n如果还是不行，可能是启封不支持这种格式。", "The archive may be incomplete or damaged. Please download it again.\nIf that doesn't help, Qifeng may not support this format.");
        m.put("没有权限操作这个文件夹。\n如果还没开启「所有文件访问权限」，先去开启再试。", "No permission for this folder.\nIf \"All files access\" is off, turn it on and try again.");
        m.put("出错了：", "Error: ");
        m.put("密码不对", "Wrong password");
        m.put("需要密码", "Password required");
        m.put("解压文件", "Extracted");
        m.put("分卷不全，缺少后面的分卷。\n请把所有分卷（比如 part1、part2……）下载完整、放在同一个文件夹，再在启封的「文件管理」里点第一卷。",
                "Some parts of this multi-part archive are missing.\nDownload all parts (part1, part2, …) into the same folder, then tap the first part in Qifeng's Files.");
        m.put("压缩包没下载完或者已经损坏，解不开。请重新下载再试。", "The archive is incomplete or damaged and can't be extracted. Please download it again.");
        m.put("这不是能识别的 RAR 压缩包，可能已经损坏。", "This isn't a valid RAR archive. It may be damaged.");
        m.put("打不开这个文件。", "Can't open this file.");
        m.put("手机内存不够，解不开这个压缩包（它用了特别大的压缩字典）。", "Not enough memory to open this archive (it uses a very large dictionary).");
        m.put("写不进文件，可能是手机存储空间不够了。", "Can't write the file. Storage may be full.");
        m.put("解压 RAR 时出错（错误码 ", "RAR extraction error (code ");
        m.put("无法创建文件夹：", "Can't create folder: ");
        m.put("这个不能放进最近删除", "This can't go to Recently deleted");
        m.put("建不了「最近删除」文件夹", "Can't create the Recently deleted folder");
        m.put("不知道原来在哪", "Original location unknown");
        m.put("原来的文件夹建不回来了：", "Can't recreate the original folder: ");
        m.put("不能复制到自己里面", "Can't copy a folder into itself");
        m.put("不能移动到自己里面", "Can't move a folder into itself");

        // 设置
        m.put("设置", "Settings");
        m.put("语言", "Language");
        m.put("跟随系统", "System");
        m.put("显示", "Display");
        m.put("在文件管理里打开压缩包时，默认解压到", "When opening an archive from Files, extract to");
        m.put("压缩包旁边", "Next to archive");
        m.put("从微信、QQ 等别的 App 打开的压缩包，总是解压到 Download/启封。", "Archives opened from other apps such as WeChat or QQ always go to Download/启封.");
        m.put("缓存", "Cache");
        m.put("缩略图和临时文件", "Thumbnails and temp files");
        m.put("清空", "Clear");
        m.put("已清空", "Cleared");
        m.put("关于", "About");
        m.put("版本", "Version");
        m.put("隐私", "Privacy");
        m.put("没有联网权限，文件只在手机上处理", "No internet permission; files stay on your phone");
        m.put("开源许可", "Open-source licenses");
        m.put("点一下复制地址", "Tap to copy link");
        m.put("已复制，可以粘贴到浏览器打开", "Copied. Paste it into a browser to open");
        m.put("启封自己的代码以 Apache License 2.0 开源。", "Qifeng's own code is open source under the Apache License 2.0.");
        m.put("用到的第三方组件：", "Third-party components:");
        m.put("UnRAR 许可：只能用来解压 RAR，不能用来做 RAR 压缩软件", "UnRAR license: may only be used to extract RAR, not to create RAR archivers");
        m.put("完整条款见 GitHub 仓库里的 LICENSE 和 NOTICE 文件。", "See LICENSE and NOTICE in the GitHub repository for full terms.");
        m.put("删除%s？", "Delete %s?");
        m.put("清理%s里的旧文件", "Clean up old files in %s");
        m.put("M月d日 HH:mm", "MMM d, HH:mm");
        // v2.5 整理空间、压缩包预览
        m.put("大文件", "Large files");
        m.put("找出最占空间的文件", "Find what takes up the most space");
        m.put("重复文件", "Duplicates");
        m.put("内容完全一样的文件，只留一份", "Identical files, keep just one");
        m.put("选择", "Select");
        m.put("手机里最占空间的 %d 个文件", "The %d largest files on your phone");
        m.put("正在统计…", "Counting…");
        m.put("没找到文件", "No files found");
        m.put("这些一共 %s · 手机还剩 %s 可用", "These total %s · %s free");
        m.put("不含隐藏文件夹和 Android/data（系统不让看）", "Hidden folders and Android/data are skipped (the system blocks them)");
        m.put("内容完全一样的文件", "Files with identical content");
        m.put("正在列出文件…", "Listing files…");
        m.put("正在列出文件… %d", "Listing files… %d");
        m.put("正在比对 %d / %d", "Comparing %d / %d");
        m.put("第一次可能要一两分钟，文件多的话更久", "This may take a minute or two, longer with many files");
        m.put("重新扫描", "Rescan");
        m.put("没有发现重复文件", "No duplicates found");
        m.put("只比较 16 KB 以上的文件，不含隐藏文件夹", "Only files of 16 KB or more are compared; hidden folders are skipped");
        m.put("%d 组重复 · 只留一份可以省出 %s", "%d duplicate sets · keeping one of each frees %s");
        m.put("%d 份一样的 · 每份 %s", "%d identical copies · %s each");
        m.put("保留 · ", "Keep · ");
        m.put("一键清理 · 省出 %s", "Clean up · free %s");
        m.put("一键清理重复文件", "Clean up duplicates");
        m.put("每组保留最早的一份，其余 %d 个文件（%s）放进「最近删除」，30 天内可以恢复。", "The oldest copy in each set is kept. The other %d files (%s) go to \"Recently deleted\" and can be restored within 30 days.");
        m.put("点文件勾选，只解压需要的", "Tap files to pick only what you need");
        m.put("已选 %d 个 · 只解压选中的", "%d selected · only these will be extracted");
        m.put("用其他应用打开", "Open with another app");
        m.put("只解压这一个", "Extract just this one");
        m.put("……（只显示前 256 KB）", "… (showing the first 256 KB only)");
        // v2.6 更多聊天 App、网盘下载
        m.put("微信、QQ、Telegram、X 等存到手机的文件", "Files saved by WeChat, QQ, Telegram, X and more");
        m.put("网盘下载", "Cloud downloads");
        m.put("百度网盘、阿里云盘、夸克等下载到手机的文件", "Files downloaded from Baidu Netdisk, Aliyun Drive, Quark and more");
        m.put("网盘 App 下载到手机里的文件", "Files cloud drive apps downloaded to your phone");
        m.put("聊天 App 存到手机里的文件", "Files chat apps saved to your phone");
        m.put("还没找到网盘下载的文件", "No cloud downloads found yet");
        m.put("还没找到聊天 App 存的文件", "No files from chat apps found yet");
        m.put("启封不联网，没法直接登录网盘。先在网盘 App 里把文件下载到手机，下载好的就会出现在这里，可以直接解压。", "Qifeng works offline, so it can't sign in to cloud drives. Download files to your phone in the cloud drive app first. They'll show up here, ready to extract.");
        m.put("在聊天 App 里把文件「保存到手机」或「下载」后，就会出现在这里。", "Files you \"Save to phone\" or \"Download\" in a chat app will show up here.");
        m.put("能认出的 App：", "Supported apps: ");
        m.put("启封不联网，没法直接登录%s。先在%s App 里把文件下载到手机，下载好的就会出现在这里，可以直接解压。", "Qifeng works offline, so it can't sign in to %s. Download files to your phone in the %s app first. They'll show up here, ready to extract.");
        m.put("如果下载的文件放在它自己的私有文件夹（Android/data），安卓 11 起别的 App 都看不到。可以在它的设置里把下载位置改到手机的「Download」文件夹。", "If the app keeps downloads in its private folder (Android/data), other apps can't see them on Android 11 and later. Change its download location to your phone's \"Download\" folder in its settings.");
        m.put("在 %s 里把文件「保存到手机」或「下载」后，就会出现在这里。", "Files you \"Save to phone\" or \"Download\" in %s will show up here.");
        m.put("微博", "Weibo");
        m.put("小红书", "RedNote");
        m.put("钉钉", "DingTalk");
        m.put("企业微信", "WeCom");
        m.put("飞书", "Feishu");
        m.put("百度网盘", "Baidu Netdisk");
        m.put("阿里云盘", "Aliyun Drive");
        m.put("夸克", "Quark");
        m.put("123云盘", "123pan");
        m.put("天翼云盘", "Tianyi Cloud");
        m.put("移动云盘", "China Mobile Cloud");
        m.put("迅雷", "Xunlei");
        m.put("坚果云", "Nutstore");
        // v2.7 别的 App 送来的不是压缩包
        m.put("这不是压缩包，启封解不开。\n\n可以把它保存到手机的 Download/启封 文件夹，以后在「文件管理」里随时能找到。", "This isn't an archive, so Qifeng can't extract it.\n\nYou can save it to the Download/启封 folder on your phone and find it in Files anytime.");
        m.put("保存到手机", "Save to phone");
        m.put("正在保存…", "Saving…");
        m.put("已保存到 Download/启封", "Saved to Download/启封");
        // v2.8 7z、自选文件夹、闪退记录、外观
        m.put("%d 条", "%d");
        m.put("7z 压得更小，但压缩要慢一些。电脑上用 7-Zip、WinRAR 都能打开。7z 暂时不能设密码，要加密请选 zip。", "7z makes smaller files but takes longer. 7-Zip and WinRAR can open it on a computer. 7z can't have a password yet; choose zip to encrypt.");
        m.put("上一级", "Up");
        m.put("不再显示勾选的", "Remove checked");
        m.put("关闭", "Close");
        m.put("再添加一个", "Add another");
        m.put("只存在手机里，只记出错的代码位置，不含文件名和个人信息", "Stays on your phone. Only where the code failed — no file names or personal info");
        m.put("可能被删掉、改了名字，或者读不了。点右上角「管理」可以移除，再重新添加。", "It may have been deleted, renamed, or can't be read. Tap \"Manage\" at the top right to remove it, then add it again.");
        m.put("启封上次意外退出了", "Qifeng closed unexpectedly last time");
        m.put("外观", "Appearance");
        m.put("已删除", "Deleted");
        m.put("已复制，可以粘贴发给开发者", "Copied. You can paste it to the developer");
        m.put("已经在手机里记下出错的代码位置（不含文件名和个人信息）。在「设置 → 闪退记录」里可以复制，发给开发者帮忙修复。", "The place in the code where it failed was saved on your phone (no file names or personal info). You can copy it in Settings → Crash log and send it to the developer to help fix it.");
        m.put("我添加的", "Added by me");
        m.put("我添加的文件夹", "Folders I added");
        m.put("手动添加文件夹", "Add a folder manually");
        m.put("最多留 3 条，30 天后自动删除。启封不联网，记录不会自己发出去。", "Keeps at most 3, deleted after 30 days. Qifeng is offline, so logs are never sent anywhere on their own.");
        m.put("最近的闪退", "Recent crashes");
        m.put("查看", "View");
        m.put("正在查找文件…", "Looking for files…");
        m.put("没有闪退记录", "No crash logs");
        m.put("没认出来的 App，可以自己选它存文件的文件夹。", "For apps that weren't recognized, you can pick the folder where they save files.");
        m.put("浅色", "Light");
        m.put("深色", "Dark");
        m.put("添加", "Add");
        m.put("添加的文件夹不见了", "The added folder is missing");
        m.put("添加的文件夹里没有文件", "No files in the added folders");
        m.put("知道了", "Got it");
        m.put("管理", "Manage");
        m.put("解压到其他位置…", "Extract somewhere else…");
        m.put("解压到哪里", "Extract to");
        m.put("记录闪退原因", "Record crash causes");
        m.put("请选一个具体的文件夹，不能选整个手机", "Pick a specific folder, not the whole phone");
        m.put("这个文件夹读不了", "This folder can't be read");
        m.put("这里没有文件夹了，可以直接「选这里」", "No more folders here — you can tap \"Choose here\"");
        m.put("选网盘存文件的文件夹", "Choose the folder your cloud app saves to");
        m.put("选聊天 App 存文件的文件夹", "Choose the folder your chat app saves to");
        m.put("选这里", "Choose here");
        m.put("闪退记录", "Crash log");
        // v3.0 后台解压、批量解压
        m.put("启封忙完了", "Qifeng is done");
        m.put("点开看看结果", "Tap to see the result");
        m.put("解压进度", "Extraction progress");
        m.put("选中的里面没有压缩包", "No archives in your selection");
        m.put("%d 个压缩包，解压到哪里？", "Extract %d archives to…");
        m.put("各自压缩包的旁边", "Next to each archive");
        m.put("其他位置…", "Somewhere else…");
        m.put("正在解压第 %d 个，共 %d 个", "Extracting %d of %d");
        m.put("解压后大得离谱，没有解。确定可信的话，单独点开它", "Skipped: it would expand to a suspiciously large size. If you trust it, open it on its own");
        m.put("没有解", "Not extracted");
        m.put("每个压缩包都放在自己的文件夹里。", "Each archive has its own folder.");
        m.put("有 %d 个没解：", "%d not extracted:");
        m.put("已停下", "Stopped");
        m.put("解压好了 %d 个", "Extracted %d");
        m.put("去看看", "Show me");
        // v3.1 回到文件所在的文件夹、改名保存
        m.put("这个文件还在别的 App 里，启封进不去它的文件夹。可以改个名字，存到手机的 Download/启封 文件夹。", "This file is still inside another app, and Qifeng can't open that folder. You can rename it and save it to Download/启封 on your phone.");
        m.put("保存", "Save");
        m.put("直接返回", "Just go back");
        m.put("文件名", "File name");
        m.put("这不是压缩包，已打开它所在的文件夹", "Not an archive. Opened the folder it's in");
        m.put("上次没解完", "Last extraction didn't finish");
        m.put("启封上次解压到一半被关掉了，这里面的文件不全：\n\n%s\n\n要删掉吗？会先放进「最近删除」，30 天内可以恢复。", "Qifeng was closed halfway through extracting, so the files here are incomplete:\n\n%s\n\nDelete? It goes to “Recently deleted” first and can be restored within 30 days.");
        m.put("留着", "Keep");
        m.put("文件夹套得太深了，没法复制", "These folders are nested too deeply to copy");
        m.put("文件夹套得太深了，没法压缩", "These folders are nested too deeply to compress");
    }
}
