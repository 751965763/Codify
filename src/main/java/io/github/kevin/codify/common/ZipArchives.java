package io.github.kevin.codify.common;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/**
 * zip 读取工具：兼容中文 Windows 压缩包里的 GBK 条目名。
 *
 * <p>JDK 的 {@link ZipInputStream} 按构造时给定的字符集<strong>严格</strong>解码条目名，
 * 而中文 Windows 用资源管理器 / 部分压缩工具打出的 zip，条目名是 GBK 且未置 UTF-8 标志位（EFS），
 * 用 UTF-8 读取会直接抛 {@code invalid LOC header (bad entry name)}，
 * 表现为「导入失败：invalid LOC header (bad entry name)」。
 *
 * <p>处理方式分两步，避免解压到一半才发现编码不对而留下半截文件：
 * <ol>
 *   <li>先用「只扫条目名」的预扫描，在 UTF-8 → GBK → GB18030 中选出能读出全部条目名的编码；</li>
 *   <li>再用该编码正式解压，逐条目回调给调用方。</li>
 * </ol>
 * 预扫描会解压一遍数据（ZipInputStream 必须消费完当前条目才能定位下一个本地头），
 * 因此大包会多一次解压开销；换来的是编码错误能在写盘之前被发现。
 */
public final class ZipArchives {

    /** 条目回调：只回调文件条目，目录条目已跳过。 */
    @FunctionalInterface
    public interface EntryHandler {
        /**
         * @param rawName 条目原始名（未做分隔符归一化，调用方自行处理反斜杠）
         * @param bytes   条目解压后的内容
         */
        void handle(String rawName, byte[] bytes) throws IOException;
    }

    /** 编码探测顺序：UTF-8 优先（平台自产归档与合规工具），其后是中文 Windows 常见的 GBK / GB18030。 */
    private static final List<Charset> CANDIDATES = List.of(
            StandardCharsets.UTF_8,
            Charset.forName("GBK"),
            Charset.forName("GB18030"));

    private ZipArchives() {
    }

    /**
     * 逐个回调 zip 内的文件条目（目录条目跳过）。
     *
     * @throws IOException 不是 zip、已损坏，或条目名编码在候选字符集中均无法识别
     */
    public static void forEachEntry(byte[] zipBytes, EntryHandler handler) throws IOException {
        requireZipSignature(zipBytes);
        Charset charset = detectCharset(zipBytes);
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes), charset)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                handler.handle(entry.getName(), zip.readAllBytes());
            }
        } catch (ZipException e) {
            throw new IOException("压缩包已损坏：" + e.getMessage(), e);
        }
    }

    /**
     * 校验 zip 签名，避免把 rar / 7z / 未下载完整的文件当成 zip 解析出晦涩报错。
     *
     * <p>本地文件头 {@code PK\003\004}、空包 {@code PK\005\006}、分卷 {@code PK\007\008} 均视为合法。
     */
    public static void requireZipSignature(byte[] bytes) throws IOException {
        boolean zip = bytes != null && bytes.length >= 4
                && bytes[0] == 'P' && bytes[1] == 'K'
                && ((bytes[2] == 3 && bytes[3] == 4)
                || (bytes[2] == 5 && bytes[3] == 6)
                || (bytes[2] == 7 && bytes[3] == 8));
        if (!zip) {
            throw new IOException("不是有效的 zip 文件（可能是 rar/7z，或文件已损坏/未下载完整）");
        }
    }

    /** 只扫条目名探测可用编码；候选全部失败时抛出可读的中文原因。 */
    private static Charset detectCharset(byte[] zipBytes) throws IOException {
        IOException last = null;
        for (Charset cs : CANDIDATES) {
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes), cs)) {
                while (zip.getNextEntry() != null) {
                    zip.closeEntry();
                }
                return cs;
            } catch (IOException e) {
                // 典型：invalid LOC header (bad entry name)，换下一个编码再试
                last = e;
            }
        }
        throw new IOException("压缩包已损坏或条目名编码无法识别"
                + "（建议用 7-Zip / WinRAR 重新压缩为 zip）："
                + (last == null ? "未知错误" : last.getMessage()), last);
    }
}
