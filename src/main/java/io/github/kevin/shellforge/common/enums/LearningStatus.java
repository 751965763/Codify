package io.github.kevin.shellforge.common.enums;

/**
 * 学习状态枚举（DB 以字符串存储）。
 */
public enum LearningStatus {

    /** 学习中（时长未达标） */
    LEARNING("LEARNING"),
    /** 已学完（累计时长达标） */
    DONE("DONE");

    private final String value;

    LearningStatus(String value) {
        this.value = value;
    }

    /** 取得与数据库一致的字符串值。 */
    public String getValue() {
        return value;
    }

    /** 由字符串反查枚举（忽略大小写），无匹配返回 {@code null}。 */
    public static LearningStatus fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (LearningStatus status : values()) {
            if (status.value.equalsIgnoreCase(value)) {
                return status;
            }
        }
        return null;
    }
}
