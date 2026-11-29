package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThat;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import jakarta.validation.Valid;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestBody;

@DisplayName("主机密钥管理端点安全契约")
class SshKnownHostControllerSecurityTest {

    @Test
    @DisplayName("查询与写入权限分离，super-admin 通过既有通配符机制放行")
    void permissionsAreExplicit() throws Exception {
        assertThat(permission("list")).containsExactly("ssh-known-host:list");
        assertThat(permission("get")).containsExactly("ssh-known-host:list");
        assertThat(permission("register")).containsExactly("ssh-known-host:manage");
        assertThat(permission("update")).containsExactly("ssh-known-host:manage");
        assertThat(permission("delete")).containsExactly("ssh-known-host:manage");
    }

    @Test
    @DisplayName("所有写端点具备完整审计注解与正确操作类型")
    void writesAreAudited() throws Exception {
        assertAudit("register", OperTypeEnum.ADD);
        assertAudit("update", OperTypeEnum.UPDATE);
        assertAudit("delete", OperTypeEnum.DELETE);
    }

    @Test
    @DisplayName("登记与轮换请求体显式启用 Bean Validation")
    void requestBodiesAreValidated() throws Exception {
        for (String name : new String[] {"register", "update"}) {
            Class<?>[] parameterTypes = name.equals("register")
                    ? new Class<?>[] {io.github.kevin.codify.web.dto.req.SshKnownHostRequest.class}
                    : new Class<?>[] {Long.class, io.github.kevin.codify.web.dto.req.SshKnownHostRequest.class};
            Method method = SshKnownHostController.class.getMethod(name, parameterTypes);
            assertThat(Arrays.stream(method.getParameters())
                    .filter(parameter -> parameter.isAnnotationPresent(RequestBody.class))
                    .allMatch(parameter -> parameter.isAnnotationPresent(Valid.class))).isTrue();
        }
    }

    private static String[] permission(String methodName) throws Exception {
        Method method = Arrays.stream(SshKnownHostController.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        return method.getAnnotation(SaCheckPermission.class).value();
    }

    private static void assertAudit(String methodName, OperTypeEnum type) throws Exception {
        Method method = Arrays.stream(SshKnownHostController.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        OperationLog audit = method.getAnnotation(OperationLog.class);
        assertThat(audit).isNotNull();
        assertThat(audit.value()).isNotBlank();
        assertThat(audit.menuName()).isEqualTo("主机密钥管理");
        assertThat(audit.type()).isEqualTo(type);
    }
}
