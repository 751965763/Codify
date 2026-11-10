package io.github.kevin.shellforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * V15 远程文件管理：{@link FileManagerPathUtils} 纯单元测试。
 *
 * <p>只测静态工具，不启动 Spring 上下文、不依赖 MySQL / Mockito。
 */
@DisplayName("FileManagerPathUtils 路径工具")
class FileManagerPathUtilsTest {

    @Test
    @DisplayName("normalize 规范化重复斜杠 / 点段 / 尾斜杠")
    void normalize_collapsesSegments() {
        assertEquals("/home/user/docs", FileManagerPathUtils.normalize("/home//user/./docs/"));
        assertEquals("/", FileManagerPathUtils.normalize("/"));
        assertEquals("/home/user", FileManagerPathUtils.normalize("/home/user/../user"));
        assertEquals("/a/b", FileManagerPathUtils.normalize("/a/./b/../b"));
    }

    @Test
    @DisplayName("normalize 拒绝越过根目录的 ..")
    void normalize_rejectsEscape() {
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize("/../../etc"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize("/home/../../etc"));
    }

    @Test
    @DisplayName("normalize 拒绝相对路径与非法字符")
    void normalize_rejectsIllegal() {
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize("relative/path"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize(""));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize(null));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize("/home\\user"));
        assertThrows(BusinessException.class,
                () -> FileManagerPathUtils.normalize("/home" + (char) 0 + "user"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.normalize("/home\nuser"));
    }

    @Test
    @DisplayName("validateName 拒绝非法名称、接受合法名称")
    void validateName_rules() {
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName(".."));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName("."));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName("a/b"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName(""));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName(null));
        assertThrows(BusinessException.class,
                () -> FileManagerPathUtils.validateName("a" + (char) 1 + "b"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.validateName("a:b"));
        assertEquals("my file.txt", FileManagerPathUtils.validateName("  my file.txt  "));
        assertEquals("中文目录", FileManagerPathUtils.validateName("中文目录"));
    }

    @Test
    @DisplayName("join 拼接并校验父路径与名称")
    void join_rules() {
        assertEquals("/home/user/new", FileManagerPathUtils.join("/home/user", "new"));
        assertEquals("/new", FileManagerPathUtils.join("/", "new"));
        assertEquals("/home/user/new", FileManagerPathUtils.join("/home//user/.", "new"));
        assertThrows(BusinessException.class, () -> FileManagerPathUtils.join("/home", "../x"));
    }

    @Test
    @DisplayName("isUnder 写操作根目录判定")
    void isUnder_rules() {
        List<String> roots = List.of("/home", "/tmp");
        assertTrue(FileManagerPathUtils.isUnder("/home/user/a", roots));
        assertTrue(FileManagerPathUtils.isUnder("/home", roots));
        assertTrue(FileManagerPathUtils.isUnder("/tmp/x", roots));
        assertFalse(FileManagerPathUtils.isUnder("/etc/passwd", roots));
        assertFalse(FileManagerPathUtils.isUnder("/home2/x", roots));
        // root 为 / 时匹配所有路径
        assertTrue(FileManagerPathUtils.isUnder("/etc/passwd", List.of("/")));
    }
}
