package io.github.kevin.codify.common.enums;

import java.util.Locale;

public enum ExamStatus {
    DRAFT,
    PUBLISHED,
    WITHDRAWN;

    public String getValue() {
        return name();
    }

    public static ExamStatus fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
