package com.jieyahe.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

/** 测试用的小工具：造文件、读文件、一个不取消的进度。 */
final class TestFiles {

    private TestFiles() {}

    static File write(File f, byte[] b) throws IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), b);
        return f;
    }

    static File write(File root, String path) throws IOException {
        return write(new File(root, path), path.getBytes());
    }

    static byte[] random(int n, long seed) {
        byte[] b = new byte[n];
        new Random(seed).nextBytes(b);
        return b;
    }

    static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()));
    }

    static final Archives.Progress GO = new Archives.Progress() {
        public boolean cancelled() { return false; }
        public void onFile(String n) {}
        public void onBytes(long n) {}
    };

    static final Archives.Progress STOP = new Archives.Progress() {
        public boolean cancelled() { return true; }
        public void onFile(String n) {}
        public void onBytes(long n) {}
    };
}
