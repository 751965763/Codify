package io.github.kevin.codify.workspace;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 脱敏引擎（FR-06-06）：求助打包前的凭据类文件与字符串处理。
 *
 * <p>两层规则（SRS 13 章）：
 * <ol>
 *   <li>文件名黑名单 → 整体排除（.env、密钥、凭据类）；</li>
 *   <li>内容正则 → 值打码为 {@code [REDACTED]}（password/token/api-key/私钥块/AWS AK）。</li>
 * </ol>
 * 学生端在二次确认预览中可见 masked/excluded 标记并逐项确认（FR-06-06）。
 */
public final class MaskingEngine {

    /** 文件名黑名单：整体排除。 */
    private static final List<Pattern> EXCLUDE_PATTERNS = List.of(
            Pattern.compile("(^|/)\\.env(\\..*)?$"),
            Pattern.compile("(^|/).*\\.pem$"),
            Pattern.compile("(^|/).*\\.key$"),
            Pattern.compile("(^|/).*\\.p12$"),
            Pattern.compile("(^|/).*\\.keystore$"),
            Pattern.compile("(^|/)credentials.*$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)secrets?\\..*$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)\\.npmrc$"),
            Pattern.compile("(^|/)\\.git-credentials$")
    );

    /** 内容脱敏正则：key=value / key: value 形态的凭据值打码。 */
    private static final List<Pattern> CONTENT_PATTERNS = List.of(
            // password: xxx / PASSWORD=xxx / api_key: xxx 等（JSON/YAML/属性文件通用）
            Pattern.compile(
                    "((?:password|passwd|pwd|secret|token|api[_-]?key|access[_-]?key|client[_-]?secret)"
                            + "\\s*[\"']?\\s*[:=]\\s*[\"']?)([^\"',\\s}\\]]{4,})",
                    Pattern.CASE_INSENSITIVE),
            // Bearer / sk- / ghp_ 形态的裸令牌
            Pattern.compile("(Bearer\\s+)[A-Za-z0-9._-]{12,}"),
            Pattern.compile("\\b(sk-[A-Za-z0-9]{16,})"),
            Pattern.compile("\\b(ghp_[A-Za-z0-9]{20,})"),
            // AWS Access Key
            Pattern.compile("\\b(AKIA[0-9A-Z]{16})\\b"),
            // PEM 私钥块整体打码
            Pattern.compile("(-----BEGIN [A-Z ]*PRIVATE KEY-----)[\\s\\S]*?(-----END [A-Z ]*PRIVATE KEY-----)")
    );

    private static final String REDACTED = "$1[REDACTED]";

    private MaskingEngine() {
    }

    /** 文件是否按黑名单整体排除（FR-06-06）。 */
    public static boolean isExcluded(String path) {
        for (Pattern p : EXCLUDE_PATTERNS) {
            if (p.matcher(path).matches()) {
                return true;
            }
        }
        return false;
    }

    /** 内容是否命中脱敏规则。 */
    public static boolean needsMasking(String content) {
        for (Pattern p : CONTENT_PATTERNS) {
            if (p.matcher(content).find()) {
                return true;
            }
        }
        return false;
    }

    /** 内容脱敏：凭据值替换为 [REDACTED]（保留键名，方便教师理解上下文）。 */
    public static String mask(String content) {
        String result = content;
        for (Pattern p : CONTENT_PATTERNS) {
            // 私钥块是多行整体替换，单独处理为固定占位
            if (p.pattern().contains("PRIVATE KEY")) {
                result = p.matcher(result).replaceAll("$1\\n[REDACTED PRIVATE KEY]\\n$2");
            } else {
                result = p.matcher(result).replaceAll(REDACTED);
            }
        }
        return result;
    }
}
