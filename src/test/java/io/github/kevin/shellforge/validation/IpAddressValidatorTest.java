package io.github.kevin.shellforge.validation;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IpAddressValidator 单元测试：合法 IPv4 通过；null 交予 @NotBlank；非法格式拒绝。
 *
 * <p>纯单元：直接 new 校验器并调用 {@code isValid}，不依赖 Spring。
 */
@DisplayName("IpAddressValidator IPv4 校验")
class IpAddressValidatorTest {

    private final IpAddressValidator validator = new IpAddressValidator();

    @Test
    @DisplayName("合法 IPv4 地址应通过")
    void validIpv4_passes() {
        assertThat(validator.isValid("192.168.1.1", null)).isTrue();
        assertThat(validator.isValid("10.0.0.255", null)).isTrue();
        assertThat(validator.isValid("0.0.0.0", null)).isTrue();
        assertThat(validator.isValid("255.255.255.255", null)).isTrue();
        assertThat(validator.isValid("1.2.3.4", null)).isTrue();
    }

    @Test
    @DisplayName("null 返回 true（由 @NotBlank 负责必填校验）")
    void nullReturnsTrue_handledByNotBlank() {
        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    @DisplayName("非法格式应被拒绝")
    void invalidIp_rejected() {
        // 单段超过 255
        assertThat(validator.isValid("256.1.1.1", null)).isFalse();
        // 首段超过 255
        assertThat(validator.isValid("999.1.1.1", null)).isFalse();
        // 非数字
        assertThat(validator.isValid("abc", null)).isFalse();
        // 段数不足
        assertThat(validator.isValid("1.2.3", null)).isFalse();
        // 段数过多
        assertThat(validator.isValid("1.2.3.4.5", null)).isFalse();
        // 空串（正则不匹配）
        assertThat(validator.isValid("", null)).isFalse();
    }
}
