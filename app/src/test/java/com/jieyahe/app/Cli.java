package com.jieyahe.app;

import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * 给 blackbox/ 里的 pytest 用的小入口：在电脑上直接调用启封真正的解压、复制代码。
 * 放在 test 目录，不会打进安装包。
 *
 * <pre>
 * Cli extract 压缩包 解压到的文件夹 [密码]   走批量解压那条路，打印 Batch.State（OK、WRONG_PASSWORD……）
 * Cli copy    源文件夹 目标文件夹           打印 OK 或 FAILED
 * </pre>
 * 加上 -Dfree=字节数，可以模拟手机只剩这么多空间；不加就当作很大。
 * 结果在标准输出，只有一行；出错时给用户看的提示在标准错误。
 */
public final class Cli {

    private Cli() {}

    public static void main(String[] a) {
        String result;
        String why = null;
        if (a[0].equals("extract")) {
            Batch.Job j = new Batch.Job(new File(a[1]), new File(a[2]));
            char[] pw = a.length > 3 ? a[3].toCharArray() : null;
            // 模拟手机的剩余空间，结果就不受这台电脑的硬盘影响：开始时有 free 字节，写进去多少就少多少
            long free = Long.getLong("free", 1L << 50);
            Batch.run(Collections.singletonList(j), pw, d -> free - FileOps.measure(d)[0], TestFiles.GO, (i, job, total) -> {});
            result = j.state.name();
            if (j.state == Batch.State.FAILED) why = MainActivity.describe(j.error);      // 用户在手机上看到的那句提示
        } else if (a[0].equals("copy")) {
            try {
                FileOps.copy(new File(a[1]), new File(a[2]), TestFiles.GO);
                result = "OK";
            } catch (Exception e) {
                result = "FAILED";
                why = MainActivity.describeOp(e);
            }
        } else {
            throw new IllegalArgumentException(a[0]);
        }
        // 固定用 UTF-8，不然 Windows 上中文原因会变成乱码
        if (why != null) new PrintStream(System.err, true, StandardCharsets.UTF_8).println(why);
        System.out.println(result);
    }
}
