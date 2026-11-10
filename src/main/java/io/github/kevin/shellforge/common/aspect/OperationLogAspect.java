package io.github.kevin.shellforge.common.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.entity.SysOperationLog;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.service.SysOperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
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
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 敏感字段名模式：忽略大小写 + 下划线/驼峰归一化后匹配 */
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "privatekey", "passphrase", "token", "secret");

    /** Query string 敏感参数脱敏正则 */
    private static final Pattern QS_SENSITIVE_PATTERN =
            Pattern.compile("([&?])(password|privateKey|passphrase|token|secret)[^=]*=([^&]*)",
                    Pattern.CASE_INSENSITIVE);

    /** oper_param 最大长度 */
    private static final int MAX_PARAM_LENGTH = 500;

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
        String operParam = extractAndDesensitizeParams(joinPoint.getArgs());

        // 未登录用户跳过日志记录（不进入 try-catch-finally，直接 proceed）
        boolean shouldLog = operUser != null && !operUser.isBlank();

        Integer responseStatus = null;
        try {
            Object result = joinPoint.proceed();
            responseStatus = 200;
            return result;
        } catch (Throwable t) {
            responseStatus = extractHttpStatus(t);
            throw t;
        } finally {
            if (shouldLog) {
                long durationMs = System.currentTimeMillis() - startTime;

                SysOperationLog logEntity = new SysOperationLog();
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
                logEntity.setCreatedAt(LocalDateTime.now());

                // V9: 根据 loginId 查 user 表获取 username 冗余存储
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

    /** 从 Sa-Token 获取当前登录用户名；未登录返回 null */
    private String getCurrentUsername() {
        try {
            Object loginId = StpUtil.getLoginId();
            return loginId != null ? loginId.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** V9: 根据当前登录用户ID查询用户名，存入日志表 username 字段 */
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
                } catch (JsonProcessingException e) {
                    sb.append(arg);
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

    /** JSON 体敏感字段脱敏：递归遍历 JSON 树，匹配敏感 key → 替换 value 为 {@code ***} */
    String desensitizeJson(String json) {
        // 先尝试 query string 脱敏
        if (json.contains("=") && (json.contains("&") || json.startsWith("?"))) {
            json = desensitizeQueryString(json);
        }
        // JSON 体脱敏
        try {
            JsonNode root = objectMapper.readTree(json);
            desensitizeNode(root);
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            // 非 JSON 格式（如 query string），直接返回
            return json;
        }
    }

    /** 递归遍历 JSON 节点，匹配敏感 key → 值替换为 {@code ***} */
    private void desensitizeNode(JsonNode node) {
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            Iterator<Map.Entry<String, JsonNode>> fields = obj.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (isSensitiveField(entry.getKey())) {
                    entry.setValue(objectMapper.getNodeFactory().textNode("***"));
                } else if (entry.getValue().isObject() || entry.getValue().isArray()) {
                    desensitizeNode(entry.getValue());
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                desensitizeNode(child);
            }
        }
    }

    /** Query string 敏感参数脱敏 */
    private String desensitizeQueryString(String qs) {
        return QS_SENSITIVE_PATTERN.matcher(qs).replaceAll("$1$2=***");
    }

    /** 判断字段名是否为敏感字段（忽略大小写 + 下划线/驼峰归一化） */
    private boolean isSensitiveField(String fieldName) {
        String normalized = fieldName.toLowerCase().replaceAll("[_\\-]", "");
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

    private ServletRequestAttributes getRequestAttributes() {
        try {
            return (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        } catch (IllegalStateException e) {
            return null;
        }
    }
}
