package io.github.kevin.codify.common.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.SysOperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

/**
 * 操作日志 AOP 切面。
 *
 * <p>拦截标注 {@link OperationLog} 的 Controller 方法，提取上下文信息后
 * 通过 {@code @Async} 异步写入 {@code sys_operation_log} 表，不阻塞业务接口响应。
 *
 * <p>切面 Order=1 确保在 Sa-Token 鉴权切面之后执行，以获取当前登录用户。
 */
@Slf4j
@Aspect
@Component
@Order(1)
@RequiredArgsConstructor
public class OperationLogAspect {

    private final SysOperationLogService sysOperationLogService;
    private final UserMapper userMapper;
    private final BeanFactory beanFactory;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExpressionParser expressionParser = new SpelExpressionParser();

    /** 敏感字段名：忽略大小写并移除下划线、连字符、点等分隔符后匹配。 */
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "privatekey", "passphrase", "token", "secret", "publickeybase64",
            "authorization", "cookie", "cookies", "credential", "credentials",
            "aeskey", "accesskey", "accesstoken", "refreshtoken", "apikey",
            "clientsecret", "sessionid", "jsessionid", "transcript", "commands", "commandoutput",
            "submitoutput", "content");

    /** Query string 敏感参数脱敏正则，覆盖起始位置、URL query 及嵌套文本。 */
    private static final Pattern QS_SENSITIVE_PATTERN = Pattern.compile(
            "(^|[&?])([^=&#]*(?:" + String.join("|", SENSITIVE_FIELDS) + ")[^=&#]*)=([^&]*)",
            Pattern.CASE_INSENSITIVE);

    /** oper_param 最大长度（保持既有 500 字符前缀 + 截断标记的约定）。 */
    private static final int MAX_PARAM_LENGTH = 500;

    /** 单个前后状态快照的最大长度。 */
    private static final int MAX_STATE_LENGTH = 2000;

    private static final String TRUNCATION_SUFFIX = "...[truncated]";
    private static final String UNSERIALIZABLE_MARKER = "[unserializable]";

    @Around("@annotation(ol)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog ol) throws Throwable {
        LocalDateTime operTime = LocalDateTime.now();
        long startTime = System.currentTimeMillis();

        // 提取上下文信息（在 proceed 前提取，避免响应已提交导致 RequestContextHolder 清空）
        String operUser = getCurrentUsername();
        String operPath = resolveOperPath(ol);
        String requestMethod = getRequestMethod();
        String operIp = extractIp();
        String userAgent = getUserAgent();
        HttpServletRequest request = getRequest();
        Object[] args = joinPoint.getArgs();
        String operParam = extractAndDesensitizeParams(args);
        // 前置状态必须在 proceed 前完成序列化，避免业务修改同一对象后污染快照。
        String beforeState = evaluateState(joinPoint, ol.beforeState(), args, null, request, false);

        // 未登录用户只执行业务，不写日志。
        boolean shouldLog = operUser != null && !operUser.isBlank();

        Integer responseStatus = null;
        Object result = null;
        try {
            result = joinPoint.proceed();
            responseStatus = 200;
            return result;
        } catch (Throwable t) {
            responseStatus = extractHttpStatus(t);
            throw t;
        } finally {
            String afterState = evaluateState(joinPoint, ol.afterState(), args, result, request, true);
            if (shouldLog) {
                long durationMs = System.currentTimeMillis() - startTime;

                SysOperationLogDTO logEntity = new SysOperationLogDTO();
                logEntity.setOperUser(operUser);
                logEntity.setOperPath(operPath);
                logEntity.setOperType(ol.type().name());
                logEntity.setOperTime(operTime);
                logEntity.setOperIp(operIp);
                logEntity.setUserAgent(userAgent);
                logEntity.setRequestMethod(requestMethod);
                logEntity.setResponseStatus(responseStatus);
                logEntity.setDurationMs((int) durationMs);
                logEntity.setOperParam(operParam);
                logEntity.setBeforeState(beforeState);
                logEntity.setAfterState(afterState);
                logEntity.setCreatedAt(LocalDateTime.now());

                // 根据 loginId 查 user 表获取 username 冗余存储
                String username = resolveUsername();
                logEntity.setUsername(username);

                try {
                    sysOperationLogService.saveAsync(logEntity);
                } catch (Exception e) {
                    log.error("操作日志异步写入失败: operUser={}, operPath={}", operUser, operPath, e);
                }
            }
        }
    }

    /**
     * 求值并立即序列化内部注解配置的状态表达式。
     * 任何解析、Bean 调用或序列化失败只记录服务端完整堆栈，不向业务或客户端传播。
     */
    private String evaluateState(ProceedingJoinPoint joinPoint, String expression, Object[] args,
                                 Object result, HttpServletRequest request, boolean afterProceed) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        String phase = afterProceed ? "后置" : "前置";
        try {
            StandardEvaluationContext context = new StandardEvaluationContext();
            if (beanFactory != null) {
                context.setBeanResolver(new BeanFactoryResolver(beanFactory));
            }
            context.setVariable("request", request);
            Object[] arguments = args != null ? args : new Object[0];
            context.setVariable("args", arguments);
            for (int i = 0; i < arguments.length; i++) {
                context.setVariable("p" + i, arguments[i]);
            }
            if (afterProceed) {
                context.setVariable("result", result);
            }
            Object value = expressionParser.parseExpression(expression).getValue(context);
            JsonNode node = objectMapper.valueToTree(value);
            String json = objectMapper.writeValueAsString(desensitizeNode(node));
            if (json.length() > MAX_STATE_LENGTH) {
                return json.substring(0, MAX_STATE_LENGTH - TRUNCATION_SUFFIX.length())
                        + TRUNCATION_SUFFIX;
            }
            return json;
        } catch (Exception e) {
            log.error("操作日志{}状态表达式采集失败，已忽略：method={}", phase,
                    joinPoint.getSignature(), e);
            return null;
        }
    }

    /** 从 Sa-Token 获取当前登录用户名；未登录返回 null */
    private String getCurrentUsername() {
        try {
            Object loginId = StpUtil.getLoginId();
            return loginId != null ? loginId.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** 根据当前登录用户ID查询用户名，存入日志表 username 字段 */
    private String resolveUsername() {
        try {
            long loginId = StpUtil.getLoginIdAsLong();
            User user = userMapper.selectById(loginId);
            if (user != null && user.getUsername() != null) {
                return user.getUsername();
            }
        } catch (Exception ignored) {
            // 未登录或无用户信息
        }
        return "未知";
    }

    /** 从 RequestContextHolder 获取请求路径 */
    private String getRequestPath() {
        ServletRequestAttributes attrs = getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        return attrs.getRequest().getRequestURI();
    }

    /**
     * 解析操作日志中的菜单路径。
     *
     * <p>优先使用注解 {@code menuName}（中文菜单名），
     * 为空时 fallback 到 HTTP 请求路径。
     */
    private String resolveOperPath(OperationLog ol) {
        String menuName = ol.menuName();
        if (menuName != null && !menuName.isBlank()) {
            return menuName;
        }
        return getRequestPath();
    }

    /** 从 RequestContextHolder 获取请求方法 */
    private String getRequestMethod() {
        ServletRequestAttributes attrs = getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        return attrs.getRequest().getMethod();
    }

    /** 获取客户端真实 IP（含反向代理穿透） */
    private String extractIp() {
        ServletRequestAttributes attrs = getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        HttpServletRequest request = attrs.getRequest();

        // 按优先级：X-Forwarded-For → X-Real-IP → Proxy-Client-IP → WL-Proxy-Client-IP → RemoteAddr
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            // X-Forwarded-For 可能包含多级代理 IP，取第一个非代理 IP
            int commaIdx = ip.indexOf(',');
            return commaIdx > 0 ? ip.substring(0, commaIdx).trim() : ip.trim();
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        ip = request.getHeader("Proxy-Client-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        ip = request.getHeader("WL-Proxy-Client-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        return request.getRemoteAddr();
    }

    /** 获取 User-Agent */
    private String getUserAgent() {
        ServletRequestAttributes attrs = getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        String ua = attrs.getRequest().getHeader("User-Agent");
        return ua != null ? ua : "";
    }

    /** 提取方法入参并脱敏，截断至 {@value MAX_PARAM_LENGTH} 字符 */
    private String extractAndDesensitizeParams(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (Object arg : args) {
                if (arg == null) {
                    continue;
                }
                // 跳过 MultipartFile 等不可序列化的参数
                if (arg instanceof MultipartFile) {
                    continue;
                }
                // 跳过 HttpServletRequest / HttpServletResponse
                if (arg instanceof HttpServletRequest) {
                    continue;
                }
                try {
                    String json = objectMapper.writeValueAsString(arg);
                    String desensitized = desensitizeJson(json);
                    if (!sb.isEmpty()) {
                        sb.append(", ");
                    }
                    sb.append(desensitized);
                } catch (Exception e) {
                    // 绝不回退到 Object.toString()：它可能输出密码、令牌或整个对象内容。
                    if (!sb.isEmpty()) {
                        sb.append(", ");
                    }
                    sb.append(UNSERIALIZABLE_MARKER);
                }
            }
            String result = sb.toString();
            if (result.length() > MAX_PARAM_LENGTH) {
                result = result.substring(0, MAX_PARAM_LENGTH) + "...[truncated]";
            }
            return result;
        } catch (Exception e) {
            return "[param extraction failed]";
        }
    }

    /** JSON 体敏感字段脱敏：递归遍历对象、数组及文本节点中的 query 参数。 */
    String desensitizeJson(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            return root != null ? objectMapper.writeValueAsString(desensitizeNode(root)) : json;
        } catch (JsonProcessingException e) {
            // 非 JSON 格式（如裸 query string）也必须脱敏后返回。
            return desensitizeQueryString(json);
        }
    }

    /** 递归遍历 JSON 节点，敏感 key 整体替换，文本节点中的 query 参数逐个替换。 */
    private JsonNode desensitizeNode(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            Iterator<Map.Entry<String, JsonNode>> fields = obj.properties().iterator();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (isSensitiveField(entry.getKey())) {
                    entry.setValue(objectMapper.getNodeFactory().textNode("***"));
                } else {
                    entry.setValue(desensitizeNode(entry.getValue()));
                }
            }
        } else if (node.isArray()) {
            ArrayNode array = (ArrayNode) node;
            for (int i = 0; i < array.size(); i++) {
                array.set(i, desensitizeNode(array.get(i)));
            }
        } else if (node.isTextual()) {
            return TextNode.valueOf(desensitizeQueryString(node.textValue()));
        }
        return node;
    }

    /** Query string 敏感参数脱敏，保留非敏感参数及 URL 原文。 */
    private String desensitizeQueryString(String qs) {
        Matcher matcher = QS_SENSITIVE_PATTERN.matcher(qs);
        StringBuffer sanitized = new StringBuffer();
        while (matcher.find()) {
            String replacement = matcher.group(1) + matcher.group(2) + "=***";
            matcher.appendReplacement(sanitized, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sanitized);
        return sanitized.toString();
    }

    /** 判断字段名是否为敏感字段（忽略大小写并归一化分隔符）。 */
    private boolean isSensitiveField(String fieldName) {
        String normalized = fieldName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return SENSITIVE_FIELDS.contains(normalized);
    }

    /** 从异常中提取 HTTP 状态码（简易映射） */
    private Integer extractHttpStatus(Throwable t) {
        // 尝试从异常类名推断状态码
        String className = t.getClass().getSimpleName();
        if (className.contains("Unauthorized") || className.contains("NotLogin")) {
            return 401;
        }
        if (className.contains("Forbidden") || className.contains("Permission")) {
            return 403;
        }
        if (className.contains("NotFound")) {
            return 404;
        }
        if (className.contains("Business") || className.contains("Validation")) {
            return 400;
        }
        return 500;
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attrs = getRequestAttributes();
        return attrs != null ? attrs.getRequest() : null;
    }

    private ServletRequestAttributes getRequestAttributes() {
        try {
            return (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        } catch (IllegalStateException e) {
            return null;
        }
    }
}
