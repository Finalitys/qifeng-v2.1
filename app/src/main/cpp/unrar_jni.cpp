// 启封：调用 RarLab 官方 unrar 库（third_party/unrar）解 RAR4 / RAR5。
//
// UnRAR source code may be used in any software to handle RAR archives without
// limitations free of charge, but cannot be used to develop RAR (WinRAR)
// compatible archiver and to re-create RAR compression algorithm, which is
// proprietary. Distribution of modified UnRAR source code in separate form or
// as a part of other software is permitted, provided that full text of this
// paragraph, starting from "UnRAR source code" words, is included in license,
// or in documentation if license is not available, and in source code comments
// of resulting package.

#include <jni.h>
#include <clocale>
#include <cstdint>
#include <cstring>
#include <cwchar>
#include <string>
#include <vector>

#include "raros.hpp"
#ifdef _WIN_ALL
#include <windows.h>  // 只用于电脑上的测试版
#endif
#include "dll.hpp"

namespace {

struct Ctx {
    JNIEnv *env = nullptr;
    jobject progress = nullptr;     // Java 端 Unrar.Progress，可能为空
    jmethodID onData = nullptr;
    std::wstring password;
    bool hasPassword = false;
    bool cancelled = false;
    bool missingVolume = false;     // 分卷缺了下一卷
};

// ---- 宽字符和 Java 字符串互转（安卓上 wchar_t 是 32 位） ----

std::wstring toWide(JNIEnv *env, jstring s) {
    std::wstring out;
    if (s == nullptr) return out;
    const jsize len = env->GetStringLength(s);
    const jchar *c = env->GetStringChars(s, nullptr);
    for (jsize i = 0; i < len; i++) {
        uint32_t ch = c[i];
        if (sizeof(wchar_t) == 4 && ch >= 0xD800 && ch <= 0xDBFF && i + 1 < len) {
            uint32_t lo = c[i + 1];
            if (lo >= 0xDC00 && lo <= 0xDFFF) {
                ch = 0x10000 + ((ch - 0xD800) << 10) + (lo - 0xDC00);
                i++;
            }
        }
        out.push_back((wchar_t) ch);
    }
    env->ReleaseStringChars(s, c);
    return out;
}

jstring toJava(JNIEnv *env, const wchar_t *w) {
    std::vector<jchar> u;
    for (; *w; w++) {
        uint32_t ch = (uint32_t) *w;
        if (sizeof(wchar_t) == 4 && ch >= 0x10000) {
            ch -= 0x10000;
            u.push_back((jchar) (0xD800 + (ch >> 10)));
            u.push_back((jchar) (0xDC00 + (ch & 0x3FF)));
        } else {
            u.push_back((jchar) ch);
        }
    }
    return env->NewString(u.data(), (jsize) u.size());
}

// ---- unrar 回调 ----

int CALLBACK callback(UINT msg, LPARAM userData, LPARAM p1, LPARAM p2) {
    Ctx *ctx = reinterpret_cast<Ctx *>(userData);
    switch (msg) {
        case UCM_NEEDPASSWORDW: {
            if (!ctx->hasPassword) return -1;
            wchar_t *buf = reinterpret_cast<wchar_t *>(p1);
            size_t size = (size_t) p2;
            if (size == 0) return -1;
            wcsncpy(buf, ctx->password.c_str(), size - 1);
            buf[size - 1] = 0;
            return 1;
        }
        case UCM_NEEDPASSWORD:   // 只给宽字符版密码
            return -1;
        case UCM_CHANGEVOLUME:   // 分卷：下一卷就在同一个文件夹里 → 继续；找不到 → 记下来并停止
        case UCM_CHANGEVOLUMEW:
            if (p2 == RAR_VOL_NOTIFY) return 1;
            ctx->missingVolume = true;
            return -1;
        case UCM_LARGEDICT:      // 超大字典（RAR7 的 4GB 以上）一律拒绝，避免把手机内存撑爆
            return 0;
        case UCM_PROCESSDATA: {
            if (ctx->cancelled) return -1;
            if (ctx->progress != nullptr && ctx->env != nullptr) {
                jboolean go = ctx->env->CallBooleanMethod(ctx->progress, ctx->onData, (jint) p2);
                if (ctx->env->ExceptionCheck()) {
                    ctx->env->ExceptionClear();
                    go = JNI_FALSE;
                }
                if (!go) {
                    ctx->cancelled = true;
                    return -1;
                }
            }
            return 1;
        }
        default:
            return 0;
    }
}

struct Handle {
    HANDLE arc = nullptr;
    Ctx ctx;
    RARHeaderDataEx hd{};
    std::vector<wchar_t> nameBuf;
};

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *, void *) {
    // 让 unrar 用 UTF-8 生成文件名
    setlocale(LC_ALL, "C.UTF-8");
    return JNI_VERSION_1_6;
}

// 打开压缩包。result[0] = 错误码（0 成功），result[1] = 压缩包标志（ROADF_*）
JNIEXPORT jlong JNICALL
Java_com_jieyahe_app_Unrar_open(JNIEnv *env, jclass, jstring path, jstring password,
                                jboolean extract, jintArray result) {
    auto *h = new Handle();
    h->ctx.env = env;
    if (password != nullptr) {
        h->ctx.password = toWide(env, password);
        h->ctx.hasPassword = true;
    }
    std::wstring wpath = toWide(env, path);

    RAROpenArchiveDataEx d{};
    d.ArcNameW = const_cast<wchar_t *>(wpath.c_str());
    d.OpenMode = extract ? RAR_OM_EXTRACT : RAR_OM_LIST;
    d.Callback = callback;
    d.UserData = (LPARAM) &h->ctx;
    HANDLE arc = RAROpenArchiveEx(&d);

    jint r[2] = {(jint) d.OpenResult, (jint) d.Flags};
    env->SetIntArrayRegion(result, 0, 2, r);
    if (arc == nullptr || d.OpenResult != ERAR_SUCCESS) {
        if (arc != nullptr) RARCloseArchive(arc);
        delete h;
        return 0;
    }
    h->arc = arc;
    h->nameBuf.assign(8192, 0);
    return (jlong) h;
}

// 读下一个文件头。返回错误码（ERAR_END_ARCHIVE 表示读完）。
// name[0] = 文件名；info = {解压后大小, RHDF_* 标志, 链接类型}
JNIEXPORT jint JNICALL
Java_com_jieyahe_app_Unrar_readHeader(JNIEnv *env, jclass, jlong ptr, jobjectArray name, jlongArray info) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    h->ctx.env = env;
    memset(&h->hd, 0, sizeof(h->hd));
    h->hd.FileNameEx = h->nameBuf.data();
    h->hd.FileNameExSize = (unsigned int) h->nameBuf.size();
    int rc = RARReadHeaderEx(h->arc, &h->hd);
    if (rc != ERAR_SUCCESS) return h->ctx.missingVolume ? -2 : rc;
    const wchar_t *n = h->hd.FileNameEx != nullptr && h->hd.FileNameEx[0] != 0 ? h->hd.FileNameEx : h->hd.FileNameW;
    env->SetObjectArrayElement(name, 0, toJava(env, n));
    jlong v[3] = {
            (jlong) (((unsigned long long) h->hd.UnpSizeHigh << 32) | h->hd.UnpSize),
            (jlong) h->hd.Flags,
            (jlong) h->hd.RedirType};
    env->SetLongArrayRegion(info, 0, 3, v);
    return ERAR_SUCCESS;
}

// 处理当前文件：destName 为空则跳过，否则解压到这个完整路径。
JNIEXPORT jint JNICALL
Java_com_jieyahe_app_Unrar_process(JNIEnv *env, jclass, jlong ptr, jstring destName, jobject progress) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    h->ctx.env = env;
    h->ctx.progress = progress;
    h->ctx.cancelled = false;
    if (progress != nullptr) {
        jclass cls = env->GetObjectClass(progress);
        h->ctx.onData = env->GetMethodID(cls, "onData", "(I)Z");
        env->DeleteLocalRef(cls);
    }
    int rc;
    if (destName == nullptr) {
        rc = RARProcessFileW(h->arc, RAR_SKIP, nullptr, nullptr);
    } else {
        std::wstring dest = toWide(env, destName);
        rc = RARProcessFileW(h->arc, RAR_EXTRACT, nullptr, const_cast<wchar_t *>(dest.c_str()));
    }
    h->ctx.progress = nullptr;
    if (h->ctx.cancelled) return -1;
    if (rc != ERAR_SUCCESS && h->ctx.missingVolume) return -2;
    return rc;
}

JNIEXPORT void JNICALL
Java_com_jieyahe_app_Unrar_close(JNIEnv *, jclass, jlong ptr) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    if (h == nullptr) return;
    if (h->arc != nullptr) RARCloseArchive(h->arc);
    // 清掉内存里的密码
    std::fill(h->ctx.password.begin(), h->ctx.password.end(), L'\0');
    delete h;
}

}  // extern "C"
