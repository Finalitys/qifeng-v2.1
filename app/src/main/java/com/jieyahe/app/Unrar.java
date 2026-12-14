package com.jieyahe.app;

/** RarLab 官方 unrar 库的 Java 接口（见 src/main/cpp/unrar_jni.cpp）。 */
final class Unrar {

    static {
        System.loadLibrary("unrarjni");
    }

    private Unrar() {}

    interface Progress {
        /** 每解出一块数据调用一次；返回 false 表示取消。 */
        boolean onData(int bytes);
    }

    // 错误码（dll.hpp）
    static final int END_ARCHIVE = 10;
    static final int NO_MEMORY = 11;
    static final int BAD_DATA = 12;
    static final int BAD_ARCHIVE = 13;
    static final int UNKNOWN_FORMAT = 14;
    static final int EOPEN = 15;
    static final int ECREATE = 16;
    static final int ECLOSE = 17;
    static final int EREAD = 18;
    static final int EWRITE = 19;
    static final int UNKNOWN = 21;
    static final int MISSING_PASSWORD = 22;
    static final int BAD_PASSWORD = 24;
    static final int LARGE_DICT = 25;
    static final int CANCELLED = -1;
    static final int MISSING_VOLUME = -2;   // 分卷缺了下一卷（我们自己的码）

    // 压缩包标志
    static final int ARC_VOLUME = 0x0001;
    static final int ARC_ENC_HEADERS = 0x0080;

    // 文件标志
    static final int FILE_SPLIT_BEFORE = 0x01;
    static final int FILE_ENCRYPTED = 0x04;
    static final int FILE_DIRECTORY = 0x20;

    /** 打开压缩包；失败返回 0。result = {错误码, 压缩包标志}。 */
    static native long open(String path, String password, boolean extract, int[] result);

    /** 读下一个文件头。name[0] = 文件名；info = {大小, 文件标志, 链接类型}。 */
    static native int readHeader(long handle, String[] name, long[] info);

    /** destName 为 null 表示跳过当前文件，否则解压到这个完整路径。 */
    static native int process(long handle, String destName, Progress progress);

    static native void close(long handle);
}
