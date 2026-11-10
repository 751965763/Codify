package io.github.kevin.shellforge.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

/**
 * IPv4 地址校验器。
 *
 * <p>拒绝空值与非数字点分格式；允许合法的 IPv4 点分十进制（含 0-255 范围校验）。
 * 当值为 {@code null} 时返回 {@code true}，由 {@code @NotBlank} 负责必填校验。
 */
public class IpAddressValidator implements ConstraintValidator<IpAddress, String> {

    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}"
                    + "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        return IPV4.matcher(value).matches();
    }
}
