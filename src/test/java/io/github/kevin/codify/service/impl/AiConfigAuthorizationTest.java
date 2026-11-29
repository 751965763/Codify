package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.mapper.SysAiConfigMapper;
import io.github.kevin.codify.security.AiAccessPolicy;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.req.AiConfigSaveRequest;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

@DisplayName("AI 配置服务级权限、失败关闭与事务外连接测试")
class AiConfigAuthorizationTest {

    private final SysAiConfigMapper mapper = mock(SysAiConfigMapper.class);
    private final CryptoService cryptoService = mock(CryptoService.class);
    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final UserService userService = mock(UserService.class);
    private final AiConfigDataService dataService = mock(AiConfigDataService.class);
    private final AiAccessPolicy accessPolicy = new AiAccessPolicy(userService);
    private final AiConfigServiceImpl service = new AiConfigServiceImpl(
            mapper, cryptoService, restTemplate, accessPolicy, dataService);

    @Test
    @DisplayName("未登录不能读取全局 AI 配置")
    void anonymousCannotReadConfig() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);

            assertThatThrownBy(service::get)
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("登录");
            verifyNoInteractions(mapper, cryptoService, dataService, userService);
        }
    }

    @Test
    @DisplayName("无配置保存权限的教师不能改写全局配置")
    void teacherWithoutPermissionCannotSaveConfig() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, false, 1L);

            assertThatThrownBy(() -> service.save(validRequest()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权");
            verifyNoInteractions(mapper, cryptoService, dataService, userService);
        }
    }

    @Test
    @DisplayName("学生不能测试全局 AI 配置或借用已保存密钥")
    void studentCannotTestConfig() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(300L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);
            stp.when(() -> StpUtil.hasPermission("ai:config")).thenReturn(true);

            assertThatThrownBy(() -> service.test(validRequest()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权");
            verifyNoInteractions(mapper, cryptoService, dataService, restTemplate, userService);
        }
    }

    @Test
    @DisplayName("教师组织信息缺失时拒绝读取配置")
    void teacherWithoutOrganizationCannotReadConfig() {
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, true, null);

            assertThatThrownBy(service::get)
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("组织");
            verifyNoInteractions(mapper, cryptoService, dataService);
        }
    }

    @Test
    @DisplayName("超管可读取并脱敏全局配置")
    void superAdminCanReadMaskedConfig() {
        SysAiConfig config = new SysAiConfig();
        config.setId(1L);
        config.setProvider("openai");
        config.setApiKeyEnc("encrypted");
        when(mapper.selectById(1L)).thenReturn(config);
        when(cryptoService.decrypt("encrypted")).thenReturn("sk-test-key");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(900L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThat(service.get().getApiKeyMasked()).isEqualTo("sk-****-key");
            verifyNoInteractions(userService);
        }
    }

    @Test
    @DisplayName("同组织有权限教师可借用已保存密钥测试连接，密钥读取不进入 HTTP 方法")
    void authorizedTeacherCanTestConnectionOutsideTransaction() {
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, 1L));
        when(dataService.findApiKeyEnc()).thenReturn("encrypted");
        when(cryptoService.decrypt("encrypted")).thenReturn("sk-test-key");
        when(restTemplate.postForEntity(anyString(), any(), any())).thenReturn(ResponseEntity.ok("ok"));
        AiConfigSaveRequest request = validRequest();
        request.setApiKey("****");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, true, 1L);

            Map<String, Object> result = service.test(request);

            assertThat(result).containsEntry("success", true);
            verify(dataService).findApiKeyEnc();
            verify(restTemplate).postForEntity(anyString(), any(), any());
        }
    }

    private void teacher(MockedStatic<StpUtil> stp, boolean permitted, Long orgId) {
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);
        stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
        stp.when(() -> StpUtil.hasRole("student")).thenReturn(false);
        stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
        stp.when(() -> StpUtil.hasPermission("ai:config")).thenReturn(permitted);
        stp.when(() -> StpUtil.hasPermission("ai:config:save")).thenReturn(permitted);
        if (permitted && orgId != null) {
            when(userService.getUserDTOById(200L)).thenReturn(user(200L, orgId));
        }
    }

    private AiConfigSaveRequest validRequest() {
        AiConfigSaveRequest request = new AiConfigSaveRequest();
        request.setProvider("openai");
        request.setBaseUrl("https://example.invalid");
        request.setApiKey("test-key");
        request.setModelName("test-model");
        return request;
    }

    private UserDTO user(Long id, Long orgId) {
        UserDTO user = new UserDTO();
        user.setId(id);
        user.setOrgId(orgId);
        return user;
    }
}
