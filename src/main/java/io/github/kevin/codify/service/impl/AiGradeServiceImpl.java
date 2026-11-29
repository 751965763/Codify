package io.github.kevin.codify.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.PracticeCommand;
import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.service.AiGradeService;
import io.github.kevin.codify.service.impl.AiGradeTransactionService.Snapshot;
import io.github.kevin.codify.web.dto.resp.AiGradeResultDTO;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * AI 评分业务服务实现（V7 新增）。
 *
 * <p>通过 OpenAI 兼容 API 调用大模型对练习记录进行智能评分。
 * 评分结果独立存储在 {@code exam_record.ai_score} / {@code ai_score_detail} 字段，
 * 与原有命令序列比对评分互不影响。
 *
 * <p>事务边界：短事务读取快照 → 事务外 HTTP → 短事务重新鉴权、加锁校验并回写。
 * 异常处理策略：AI 评分失败时不抛业务异常，返回 score=0 + 错误信息 comment。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiGradeServiceImpl implements AiGradeService {

    private final AiGradeTransactionService transactionService;
    private final CryptoService cryptoService;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final int DEFAULT_AI_TIMEOUT_SECONDS = 120;

    private static final String SYSTEM_PROMPT =
            "你是一个 Linux 运维技能评分专家。你需要根据题目要求、参考答案和用户实际输入的命令序列，对用户的操作进行评分。\n\n"
            + "评分规则：\n"
            + "1. 逐条比对用户命令序列与参考答案，判断每条命令的正确性。\n"
            + "2. 命令的等价写法（如 ls -la 与 ls -l -a）视为正确。\n"
            + "3. 未执行的必需命令扣分，多余但不影响结果的命令不扣分。\n"
            + "4. 命令参数错误、目标路径错误、顺序错误等酌情扣分。\n"
            + "5. 满分 100 分，根据命令数量和重要性加权分配每条分值。\n\n"
            + "你必须以 JSON 格式输出评分结果，格式如下（不要输出其他内容）：\n"
            + "{\"score\":整数,\"maxScore\":100,\"comment\":\"评语字符串\",\"deductions\":[{\"reason\":\"扣分原因\",\"points\":负整数}]}";

    @Override
    public AiGradeResultDTO gradeByAI(Long examRecordId) {
        if (examRecordId == null) {
            return buildErrorResult("练习记录 ID 不能为空");
        }

        Snapshot snapshot;
        try {
            snapshot = transactionService.load(examRecordId);
        } catch (BusinessException e) {
            return buildErrorResult(e.getMessage());
        }

        ExamQuestion question = snapshot.question();
        SysAiConfig aiConfig = snapshot.aiConfig();
        if (aiConfig == null) {
            return buildErrorResult("AI 配置未设置，请先在「AI配置」页面配置大模型参数");
        }
        if (aiConfig.getBaseUrl() == null || aiConfig.getBaseUrl().isBlank()) {
            return buildErrorResult("AI 配置中 Base URL 为空");
        }

        String plainApiKey;
        try {
            plainApiKey = cryptoService.decrypt(aiConfig.getApiKeyEnc());
        } catch (Exception e) {
            log.warn("解密 API Key 失败");
            return buildErrorResult("解密 API Key 失败，请检查加密密钥配置");
        }
        if (plainApiKey == null || plainApiKey.isBlank()) {
            return buildErrorResult("API Key 为空，请在 AI 配置中设置");
        }

        int maxScore = question.getScore() != null ? question.getScore() : 100;
        String userPrompt = buildUserPrompt(
                question.getTitle(), question.getReferenceAnswer(), formatCommands(snapshot.commands()), maxScore);
        String modelName = aiConfig.getModelName() != null && !aiConfig.getModelName().isBlank()
                ? aiConfig.getModelName() : "gpt-3.5-turbo";
        String requestBody = buildRequestBody(modelName, userPrompt);

        String responseBody;
        try {
            String base = aiConfig.getBaseUrl().replaceAll("/+$", "");
            String url = base.endsWith("/v1") ? base + "/chat/completions" : base + "/v1/chat/completions";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(plainApiKey);
            HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<String> response = buildGradeRestTemplate(aiConfig)
                    .postForEntity(url, entity, String.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                return buildErrorResult("AI API 返回错误 HTTP " + response.getStatusCode().value());
            }
            responseBody = response.getBody();
            if (responseBody == null || responseBody.isBlank()) {
                return buildErrorResult("AI API 返回空响应");
            }
        } catch (RestClientException e) {
            log.warn("AI 评分 API 调用失败: examRecordId={}", examRecordId, e);
            return buildErrorResult("AI 评分失败: " + extractErrorMessage(e));
        }

        AiGradeResultDTO result;
        try {
            result = parseAIResponse(responseBody);
            result.setMaxScore(maxScore);
        } catch (Exception e) {
            log.warn("解析 AI 响应失败: examRecordId={}", examRecordId, e);
            return buildErrorResult("AI 评分失败: 无法解析评分结果");
        }

        try {
            String aiScoreDetailJson = OBJECT_MAPPER.writeValueAsString(result);
            if (!transactionService.persistIfUnchanged(snapshot, result, aiScoreDetailJson)) {
                return buildErrorResult("练习记录已变更，请重新评分");
            }
        } catch (BusinessException e) {
            return buildErrorResult(e.getMessage());
        } catch (Exception e) {
            log.error("更新 AI 评分结果失败: examRecordId={}", examRecordId, e);
            return buildErrorResult("更新评分结果失败");
        }
        return result;
    }

    private String buildUserPrompt(String title, String referenceAnswer, String commandsText, int maxScore) {
        return String.format(
                "【题目要求】\n%s\n\n【参考答案】\n%s\n\n【用户实际命令序列】（按执行顺序）\n%s\n\n"
                + "请根据以上信息进行评分。分值范围 0-%d 分。"
                + "注意：只返回 JSON，不要输出其他内容。",
                title != null ? title : "",
                referenceAnswer != null ? referenceAnswer : "",
                commandsText != null ? commandsText : "（无命令记录）",
                maxScore
        );
    }

    private String buildRequestBody(String modelName, String userPrompt) {
        try {
            Map<String, String> systemMsg = Map.of("role", "system", "content", SYSTEM_PROMPT);
            Map<String, String> userMsg = Map.of("role", "user", "content", userPrompt);
            Map<String, Object> body = Map.of(
                    "model", modelName,
                    "messages", List.of(systemMsg, userMsg),
                    "temperature", 1.0
            );
            return OBJECT_MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("构建请求体失败", e);
        }
    }

    @SuppressWarnings("unchecked")
    private AiGradeResultDTO parseAIResponse(String responseBody) {
        try {
            Map<String, Object> root = OBJECT_MAPPER.readValue(responseBody,
                    new TypeReference<Map<String, Object>>() {});
            List<Map<String, Object>> choices = (List<Map<String, Object>>) root.get("choices");
            if (choices == null || choices.isEmpty()) {
                throw new IllegalStateException("AI 响应中无 choices 字段");
            }
            Map<String, Object> firstChoice = choices.get(0);
            Map<String, Object> message = (Map<String, Object>) firstChoice.get("message");
            if (message == null) {
                throw new IllegalStateException("AI 响应中无 message 字段");
            }
            String content = (String) message.get("content");
            if (content == null || content.isBlank()) {
                throw new IllegalStateException("AI 响应 content 为空");
            }
            AiGradeResultDTO result = OBJECT_MAPPER.readValue(extractJson(content), AiGradeResultDTO.class);
            if (result.getDeductions() == null) {
                result.setDeductions(List.of());
            }
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("解析 AI 响应失败: " + e.getMessage(), e);
        }
    }

    private String extractJson(String content) {
        String trimmed = content.trim();
        if (trimmed.startsWith("```json")) {
            int end = trimmed.lastIndexOf("```");
            if (end > 7) {
                return trimmed.substring(7, end).trim();
            }
        }
        if (trimmed.startsWith("```")) {
            int end = trimmed.lastIndexOf("```");
            if (end > 3) {
                return trimmed.substring(3, end).trim();
            }
        }
        int braceStart = trimmed.indexOf('{');
        int braceEnd = trimmed.lastIndexOf('}');
        if (braceStart >= 0 && braceEnd > braceStart) {
            return trimmed.substring(braceStart, braceEnd + 1);
        }
        return trimmed;
    }

    private String formatCommands(List<PracticeCommand> commands) {
        if (commands.isEmpty()) {
            return "（无命令记录）";
        }
        return commands.stream()
                .map(c -> String.format("[%d] %s", c.getSeq(),
                        c.getContent() != null ? c.getContent() : ""))
                .collect(Collectors.joining("\n"));
    }

    private RestTemplate buildGradeRestTemplate(SysAiConfig config) {
        int timeout = DEFAULT_AI_TIMEOUT_SECONDS;
        if (config.getTimeoutSeconds() != null
                && config.getTimeoutSeconds() >= 10
                && config.getTimeoutSeconds() <= 300) {
            timeout = config.getTimeoutSeconds();
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(timeout));
        return new RestTemplate(factory);
    }

    private AiGradeResultDTO buildErrorResult(String errorMessage) {
        AiGradeResultDTO result = new AiGradeResultDTO();
        result.setScore(0);
        result.setMaxScore(100);
        result.setComment("AI 评分失败: " + errorMessage);
        result.setDeductions(List.of());
        return result;
    }

    private String extractErrorMessage(RestClientException e) {
        String msg = e.getMessage();
        if (msg == null) {
            return "未知网络错误";
        }
        if (msg.contains("Connect timed out") || msg.contains("connect timed out")) {
            return "连接超时，请检查 Base URL 是否正确";
        }
        if (msg.contains("Read timed out") || msg.contains("read timed out")) {
            return "读取超时，模型响应过慢";
        }
        if (msg.contains("401")) {
            return "认证失败（401），请检查 API Key 是否正确";
        }
        if (msg.contains("403")) {
            return "无权限访问（403），请检查 API Key 权限";
        }
        if (msg.contains("404")) {
            return "接口不存在（404），请检查 Base URL 是否正确";
        }
        if (msg.length() > 200) {
            return msg.substring(0, 200) + "...";
        }
        return msg;
    }
}
