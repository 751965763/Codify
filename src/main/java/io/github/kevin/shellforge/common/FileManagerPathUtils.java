package io.github.kevin.shellforge.common;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * V15 远程文件管理：纯静态路径工具，无 Spring 依赖，便于单测。
 *
 * <p>口径：所有对外暴露的远端路径必须先经 {@link #normalize(String)} 规范化，
 * 用 {@code .} / {@code ..}、重复斜杠、控制字符、反斜杠等手段穿越根目录一律拒绝；
 * 文件名经 {@link #validateName(String)} 校验；写操作再经 {@link #isUnder(String, List)}
 * 判定是否落在允许的根目录下。
 */
public final class FileManagerPathUtils {

    private FileManagerPathUtils() {
    }

    /**
     * 规范化绝对路径：必须是 {@code /} 开头；忽略空段与 {@code .}；遇 {@code ..} 弹出上一段，
     * 若弹出越过根则抛 {@link BusinessException}。返回以 {@code /} 开头的规范路径（根为 {@code /}）。
     */
    public static String normalize(String path) {
        if (path == null || path.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法路径：路径不能为空");
        }
        if (path.charAt(0) != '/') {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法路径：必须使用绝对路径");
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            // 拒绝反斜杠、NUL、C0 控制字符与 DEL（0x7f）
            if (c == '\\' || c < 0x20 || c == 0x7f) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法路径：包含非法字符");
            }
        }

        Deque<String> segments = new ArrayDeque<>();
        for (String seg : path.split("/", -1)) {
            if (seg.isEmpty() || ".".equals(seg)) {
                continue;
            }
            if ("..".equals(seg)) {
                if (segments.isEmpty()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法路径：越出根目录");
                }
                segments.removeLast();
            } else {
                segments.addLast(seg);
            }
        }
        if (segments.isEmpty()) {
            return "/";
        }
        return "/" + String.join("/", segments);
    }

    /**
     * 校验文件名 / 文件夹名：非空、长度 ≤255、不等于 {@code .} / {@code ..}，
     * 不含 {@code /}、{@code \}、NUL、控制字符及 Windows 保留字符 {@code <>:"|?*}。
     * 返回 trim 后的名字。
     */
    public static String validateName(String name) {
        if (name == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法名称：名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法名称：名称不能为空");
        }
        if (trimmed.length() > 255) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法名称：名称过长");
        }
        if (".".equals(trimmed) || "..".equals(trimmed)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法名称：名称不能为 . 或 ..");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '/' || c == '\\' || c < 0x20 || c == 0x7f
                    || c == '<' || c == '>' || c == ':' || c == '"'
                    || c == '|' || c == '?' || c == '*') {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "非法名称：包含非法字符");
            }
        }
        return trimmed;
    }

    /** 拼接待操作路径：{@code normalize(parent)} + {@code /} + {@code validateName(name)}（根不产生 {@code //}）。 */
    public static String join(String parent, String name) {
        String p = normalize(parent);
        String n = validateName(name);
        if ("/".equals(p)) {
            return "/" + n;
        }
        return p + "/" + n;
    }

    /**
     * 判断规范化路径是否落在允许的根目录下：等于某 root 或以 {@code root + "/"} 开头；
     * 任一 root 为 {@code /} 时匹配所有路径。roots 中每个元素先 normalize。
     */
    public static boolean isUnder(String normalizedPath, List<String> roots) {
        if (normalizedPath == null || roots == null || roots.isEmpty()) {
            return false;
        }
        for (String r : roots) {
            String root = normalize(r);
            if ("/".equals(root)) {
                return true;
            }
            if (normalizedPath.equals(root) || normalizedPath.startsWith(root + "/")) {
                return true;
            }
        }
        return false;
    }
}
