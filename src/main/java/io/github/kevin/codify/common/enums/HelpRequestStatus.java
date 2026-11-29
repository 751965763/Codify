package io.github.kevin.codify.common.enums;

import java.util.Arrays;
import java.util.Locale;

public enum HelpRequestStatus {
    PENDING,
    LOCATED,
    RESOLVED,
    CLOSED;

    public String getValue() {
        return name();
    }

    public static HelpRequestStatus fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Arrays.stream(values())
                .filter(status -> status.name().equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知求助状态：" + value));
    }
}
