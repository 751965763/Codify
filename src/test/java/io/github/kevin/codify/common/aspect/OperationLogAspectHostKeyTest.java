package io.github.kevin.codify.common.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.SysOperationLogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("主机密钥管理操作日志脱敏")
class OperationLogAspectHostKeyTest {

    private final OperationLogAspect aspect =
            new OperationLogAspect(mock(SysOperationLogService.class), mock(UserMapper.class),
                    mock(org.springframework.beans.factory.BeanFactory.class));

    @Test
    @DisplayName("审计保留 host/port/算法/原因，但不记录公钥 Base64 正文")
    void hostPublicKeyBodyIsMasked() {
        String json = aspect.desensitizeJson("""
                {"host":"example.com","port":22,"algorithm":"ssh-rsa",
                 "publicKeyBase64":"AAAAB3NzaC1yc2EAAAADAQABAAABAQCsecret",
                 "expectedCurrentFingerprint":"SHA256:abc","reason":"核对后登记"}
                """);

        assertThat(json).contains("example.com", "ssh-rsa", "核对后登记");
        assertThat(json).contains("publicKeyBase64\":\"***\"");
        assertThat(json).doesNotContain("AAAAB3NzaC1yc2E");
    }
}
