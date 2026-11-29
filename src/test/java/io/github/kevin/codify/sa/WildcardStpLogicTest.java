package io.github.kevin.codify.sa;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

@DisplayName("WildcardStpLogic 通配权限")
class WildcardStpLogicTest {

    private final WildcardStpLogic logic = spy(new WildcardStpLogic());

    @BeforeEach
    void setUpContext() {
        SaTokenContextMockUtil.setMockContext();
        doReturn("7").when(logic).getLoginId();
    }

    @AfterEach
    void clearContext() {
        SaTokenContextMockUtil.clearContext();
    }

    @Test
    @DisplayName("当前账号通配符放行任意权限")
    void currentAccountWildcard_allowsAnyPermission() {
        doReturn(List.of("*")).when(logic).getPermissionList();
        assertThat(logic.hasPermission("anything:new")).isTrue();
        assertThatCode(() -> logic.checkPermission("anything:new")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("指定账号通配符放行任意权限")
    void namedAccountWildcard_allowsAnyPermission() {
        doReturn(List.of("*")).when(logic).getPermissionList(7L);
        assertThat(logic.hasPermission(7L, "anything:new")).isTrue();
    }

    @Test
    @DisplayName("无通配符时仍按显式权限校验")
    void explicitPermissions_stillEnforced() {
        doReturn(List.of("host:list")).when(logic).getPermissionList();
        doReturn(List.of("host:list")).when(logic).getPermissionList(any());
        assertThat(logic.hasPermission("host:list")).isTrue();
        assertThat(logic.hasPermission("host:delete")).isFalse();
        assertThatThrownBy(() -> logic.checkPermission("host:delete")).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("空权限码不触发拒绝")
    void blankPermission_allowed() {
        assertThatCode(() -> logic.checkPermission("")).doesNotThrowAnyException();
        assertThatCode(() -> logic.checkPermission(null)).doesNotThrowAnyException();
    }
}
