package io.github.kevin.codify.common.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.SysOperationLogService;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@DisplayName("操作日志前后状态与递归脱敏")
class OperationLogAspectTest {

    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private final SysOperationLogService logService = mock(SysOperationLogService.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
    private final OperationLogAspect aspect = new OperationLogAspect(logService, userMapper, beanFactory);

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(7L);
        user.setUsername("student");
        when(userMapper.selectById(7L)).thenReturn(user);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/hosts/7");
        request.addParameter("name", "request-name");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("SpEL 支持参数、请求、Bean 与结果，并在 proceed 前冻结前置快照")
    void evaluatesBeforeAndAfterStateExpressions() throws Throwable {
        beanFactory.registerSingleton("auditStateBean", new AuditStateBean());
        Payload payload = new Payload();
        payload.setName("before");
        payload.setPassword("password-before-secret");
        ProceedingJoinPoint joinPoint = joinPoint(new Object[] {payload});
        when(joinPoint.proceed()).thenAnswer(invocation -> {
            payload.setName("after");
            payload.setPassword("password-after-secret");
            return payload;
        });
        OperationLog annotation = annotation(
                "{'argument': #p0.name, 'bean': @auditStateBean.label(#p0), "
                        + "'request': #request.getParameter('name'), 'password': #p0.password}",
                "{'result': #result.name, 'password': #result.password}");

        Object result = invoke(annotation, joinPoint);

        assertThat(result).isSameAs(payload);
        SysOperationLogDTO saved = capturedLog();
        JsonNode before = MAPPER.readTree(saved.getBeforeState());
        assertThat(before.path("argument").asText()).isEqualTo("before");
        assertThat(before.path("bean").asText()).isEqualTo("bean-before");
        assertThat(before.path("request").asText()).isEqualTo("request-name");
        assertThat(before.path("password").asText()).isEqualTo("***");
        JsonNode after = MAPPER.readTree(saved.getAfterState());
        assertThat(after.path("result").asText()).isEqualTo("after");
        assertThat(after.path("password").asText()).isEqualTo("***");
        assertThat(saved.getBeforeState()).doesNotContain("password-before-secret");
        assertThat(saved.getAfterState()).doesNotContain("password-after-secret");
        assertThat(saved.getResponseStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("状态表达式失败只记录服务端堆栈，不改变业务结果也不回传表达式")
    void expressionFailuresDoNotAffectBusinessResult() throws Throwable {
        ProceedingJoinPoint joinPoint = joinPoint(new Object[0]);
        Map<String, Object> businessResult = Map.of("ok", true);
        when(joinPoint.proceed()).thenReturn(businessResult);
        String beforeExpression = "@missingAuditBean.snapshot()";
        String afterExpression = "1 / 0";
        OperationLog annotation = annotation(beforeExpression, afterExpression);

        Object result = invoke(annotation, joinPoint);

        assertThat(result).isSameAs(businessResult);
        SysOperationLogDTO saved = capturedLog();
        assertThat(saved.getBeforeState()).isNull();
        assertThat(saved.getAfterState()).isNull();
        assertThat(saved.getResponseStatus()).isEqualTo(200);
        assertThat(MAPPER.writeValueAsString(saved))
                .doesNotContain(beforeExpression, afterExpression);
    }

    @Test
    @DisplayName("业务抛异常时原异常不变，后置状态采集失败不覆盖业务异常")
    void businessExceptionIsPreserved() throws Throwable {
        Payload payload = new Payload();
        payload.setName("before");
        ProceedingJoinPoint joinPoint = joinPoint(new Object[] {payload});
        IllegalStateException businessFailure = new IllegalStateException("business failed");
        when(joinPoint.proceed()).thenThrow(businessFailure);
        OperationLog annotation = annotation("#p0", "#result.name");

        assertThatThrownBy(() -> invoke(annotation, joinPoint)).isSameAs(businessFailure);

        SysOperationLogDTO saved = capturedLog();
        assertThat(saved.getBeforeState()).contains("\"name\":\"before\"");
        assertThat(saved.getAfterState()).isNull();
        assertThat(saved.getResponseStatus()).isEqualTo(500);
    }

    @Test
    @DisplayName("对象数组及文本中的嵌套 query 参数递归脱敏")
    void recursivelyDesensitizesArraysAndQueryParameters() throws Exception {
        String json = """
                {
                  "items": [
                    {"password": "p", "nested": {"authorization": "Bearer secret"}},
                    {"query": "?accessKey=ak&safe=yes&cookie=session"},
                    ["?aesKey=aes&credential=cred", "token=abc&safe=ok"]
                  ],
                  "url": "https://example.test/path?privateKey=private&safe=ok",
                  "clientSecret": "secret",
                  "publicKeyBase64": "public"
                }
                """;

        JsonNode sanitized = MAPPER.readTree(aspect.desensitizeJson(json));

        assertThat(sanitized.at("/items/0/password").asText()).isEqualTo("***");
        assertThat(sanitized.at("/items/0/nested/authorization").asText()).isEqualTo("***");
        assertThat(sanitized.at("/items/1/query").asText())
                .isEqualTo("?accessKey=***&safe=yes&cookie=***");
        assertThat(sanitized.at("/items/2/0").asText()).isEqualTo("?aesKey=***&credential=***");
        assertThat(sanitized.at("/items/2/1").asText()).isEqualTo("token=***&safe=ok");
        assertThat(sanitized.at("/url").asText())
                .isEqualTo("https://example.test/path?privateKey=***&safe=ok");
        assertThat(sanitized.path("clientSecret").asText()).isEqualTo("***");
        assertThat(sanitized.path("publicKeyBase64").asText()).isEqualTo("***");

        String rawQuery = aspect.desensitizeJson(
                "?password=p&privateKey=k&passphrase=x&token=t&secret=s"
                        + "&authorization=a&cookie=c&credential=cr&aesKey=ae&accessKey=ac&safe=1");
        assertThat(rawQuery).isEqualTo(
                "?password=***&privateKey=***&passphrase=***&token=***&secret=***"
                        + "&authorization=***&cookie=***&credential=***&aesKey=***&accessKey=***&safe=1");
    }

    @Test
    @DisplayName("终端原文与命令内容不会进入操作审计")
    void terminalPayloadsAreFullyRedacted() throws Exception {
        String sanitized = aspect.desensitizeJson("""
                {
                  "transcript": "terminal-secret-transcript",
                  "commands": ["rm -rf secret-path"],
                  "commandOutput": "terminal-secret-output",
                  "submitOutput": "submit-secret-output",
                  "content": "answer-secret-content",
                  "safe": "kept"
                }
                """);

        JsonNode node = MAPPER.readTree(sanitized);
        assertThat(node.path("transcript").asText()).isEqualTo("***");
        assertThat(node.path("commands").asText()).isEqualTo("***");
        assertThat(node.path("commandOutput").asText()).isEqualTo("***");
        assertThat(node.path("submitOutput").asText()).isEqualTo("***");
        assertThat(node.path("content").asText()).isEqualTo("***");
        assertThat(node.path("safe").asText()).isEqualTo("kept");
        assertThat(sanitized).doesNotContain("terminal-secret", "secret-path", "answer-secret");
    }

    @Test
    @DisplayName("不可序列化参数和状态绝不回退 toString")
    void unserializableValuesNeverFallBackToToString() throws Throwable {
        AtomicBoolean toStringCalled = new AtomicBoolean();
        String secret = "toString-must-never-leak";
        UnserializableValue value = new UnserializableValue(secret, toStringCalled);
        ProceedingJoinPoint joinPoint = joinPoint(new Object[] {value});
        when(joinPoint.proceed()).thenReturn(value);
        OperationLog annotation = annotation("#p0", "#result");

        Object result = invoke(annotation, joinPoint);

        assertThat(result).isSameAs(value);
        SysOperationLogDTO saved = capturedLog();
        assertThat(saved.getOperParam()).isEqualTo("[unserializable]");
        assertThat(saved.getBeforeState()).isNull();
        assertThat(saved.getAfterState()).isNull();
        assertThat(MAPPER.writeValueAsString(saved)).doesNotContain(secret);
        assertThat(toStringCalled).isFalse();
    }

    @Test
    @DisplayName("请求参数与前后状态分别按既有上限截断")
    void truncatesRequestParametersAndStateSnapshots() throws Throwable {
        String largeValue = "x".repeat(5000);
        ProceedingJoinPoint joinPoint = joinPoint(new Object[] {largeValue});
        when(joinPoint.proceed()).thenReturn(largeValue);
        OperationLog annotation = annotation("#p0", "#result");

        invoke(annotation, joinPoint);

        SysOperationLogDTO saved = capturedLog();
        assertThat(saved.getOperParam()).hasSize(500 + "...[truncated]".length())
                .endsWith("...[truncated]");
        assertThat(saved.getBeforeState()).hasSize(2000).endsWith("...[truncated]");
        assertThat(saved.getAfterState()).hasSize(2000).endsWith("...[truncated]");
    }

    private Object invoke(OperationLog annotation, ProceedingJoinPoint joinPoint) throws Throwable {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginId).thenReturn("7");
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            return aspect.around(joinPoint, annotation);
        }
    }

    private SysOperationLogDTO capturedLog() {
        ArgumentCaptor<SysOperationLogDTO> captor = ArgumentCaptor.forClass(SysOperationLogDTO.class);
        verify(logService).saveAsync(captor.capture());
        return captor.getValue();
    }

    private ProceedingJoinPoint joinPoint(Object[] args) {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(args);
        when(joinPoint.getSignature()).thenReturn(mock(Signature.class));
        return joinPoint;
    }

    private OperationLog annotation(String beforeState, String afterState) {
        OperationLog annotation = mock(OperationLog.class);
        when(annotation.type()).thenReturn(OperTypeEnum.OTHER);
        when(annotation.menuName()).thenReturn("测试菜单");
        when(annotation.beforeState()).thenReturn(beforeState);
        when(annotation.afterState()).thenReturn(afterState);
        return annotation;
    }

    public static class AuditStateBean {
        public String label(Payload payload) {
            return "bean-" + payload.getName();
        }
    }

    public static class Payload {
        private String name;
        private String password;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static final class UnserializableValue {
        private final String secret;
        private final AtomicBoolean toStringCalled;

        private UnserializableValue(String secret, AtomicBoolean toStringCalled) {
            this.secret = secret;
            this.toStringCalled = toStringCalled;
        }

        public String getSecret() {
            throw new IllegalStateException("cannot serialize " + secret);
        }

        @Override
        public String toString() {
            toStringCalled.set(true);
            return secret;
        }
    }
}
