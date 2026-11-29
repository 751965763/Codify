package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamQuestionOrg;
import io.github.kevin.codify.entity.ExamQuestionRef;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamQuestionOrgMapper;
import io.github.kevin.codify.mapper.ExamQuestionRefMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.ChapterRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.QuestionRow;
import io.github.kevin.codify.service.ExamQuestionService;
import io.github.kevin.codify.web.vo.ExamChapterVO;
import io.github.kevin.codify.web.dto.req.ExamQuestionCreateRequest;
import io.github.kevin.codify.web.dto.resp.ExamPracticeQuestionDTO;
import io.github.kevin.codify.web.dto.resp.ExamQuestionDTO;
import io.github.kevin.codify.web.dto.req.ExamQuestionUpdateRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 上机题目业务服务实现（MyBatis-Plus 版 + 多租户 visibleScope 可见性）。
 *
 * <p>visibleScope 取值：
 * <ul>
 *   <li>{@code PUBLIC} — 所有人可见</li>
 *   <li>{@code ORGANIZATION} — 关联 exam_question_org 表中的组织可见</li>
 *   <li>{@code PRIVATE} — 仅创建者自己可见</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ExamQuestionServiceImpl implements ExamQuestionService {

    private final ExamQuestionMapper examQuestionMapper;
    private final ExamQuestionOrgMapper examQuestionOrgMapper;
    private final UserMapper userMapper;
    // V11 新增：题目被试卷引用校验（QBK-06 删除保护）
    private final ExamQuestionRefMapper examQuestionRefMapper;
    private static final int ENRICH_BATCH_SIZE = 500;

    @Override
    @Transactional(readOnly = true)
    public PageResult<ExamQuestionDTO> page(
            String keyword, String difficulty, Boolean isOnline, Long chapterId,
            String questionType, long current, long size) {
        requirePermission("exam:question:list");
        long pageCurrent = Math.max(1, current);
        long pageSize = Math.max(1, Math.min(size, 100));
        IPage<QuestionRow> rows = examQuestionMapper.selectQuestionPage(
                new Page<>(pageCurrent, pageSize), keyword, difficulty, isOnline,
                chapterId, questionType);
        return new PageResult<>(toDTOs(rows.getRecords()), rows.getTotal(),
                rows.getCurrent(), rows.getSize(), rows.getPages());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamQuestionDTO> listOnline() {
        Long userId = requireOnlineReader();
        List<QuestionRow> rows = examQuestionMapper.selectOnlineQuestions(
                userId, getUserOrgId(userId));
        List<ExamQuestionDTO> result = toDTOs(rows);
        if (!canReadAnswers()) {
            result.forEach(this::stripAnswerForStudents);
        }
        return result;
    }

    /** 已登录且具备练习列表权限才允许读取；身份或权限解析异常均拒绝。 */
    private Long requireOnlineReader() {
        requirePermission("exam:list");
        Long userId = currentUserId();
        if (userId == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "登录身份无效，无法读取题目");
        }
        return userId;
    }

    private void requirePermission(String permission) {
        try {
            if (!StpUtil.isLogin() || !StpUtil.hasPermission(permission)) {
                throw new BusinessException(ApiCode.FORBIDDEN, "无权执行该操作");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.FORBIDDEN, "权限校验失败，无法执行该操作");
        }
    }

    private boolean canReadAnswers() {
        try {
            return StpUtil.hasPermission("exam:question:list");
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * V17：练习列表不下发参考答案与客观题内容（objectiveContent 含 correctKeys）。
     * 教师端题目管理走 {@code page}/{@code getById}（exam:question:list），仍可见完整字段。
     */
    private ExamQuestionDTO stripAnswerForStudents(ExamQuestionDTO dto) {
        dto.setReferenceAnswer(null);
        dto.setObjectiveContent(null);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamChapterVO> listOnlineByChapter() {
        Long userId = requireOnlineReader();
        List<ChapterRow> groups = examQuestionMapper.selectOnlineChapterQuestions(
                userId, getUserOrgId(userId));
        List<QuestionRow> rows = groups.stream()
                .flatMap(group -> group.getQuestions().stream())
                .filter(Objects::nonNull)
                .filter(question -> question.getId() != null)
                .toList();
        Map<Long, List<Long>> orgIds = loadOrgIds(rows);
        boolean canReadAnswers = canReadAnswers();
        List<ExamChapterVO> result = new ArrayList<>(groups.size());
        for (ChapterRow group : groups) {
            ExamChapterVO vo = new ExamChapterVO();
            vo.setChapterId(group.getChapterId());
            vo.setChapterName(group.getChapterName());
            vo.setSort(group.getSort());
            vo.setTotalQuestions(group.getTotalQuestions());
            vo.setCompletedQuestions(group.getCompletedQuestions());
            vo.setUnlocked(group.getUnlocked());
            vo.setQuestions(group.getQuestions().stream()
                    .filter(Objects::nonNull)
                .filter(question -> question.getId() != null)
                    .map(question -> toDTO(question, orgIds.get(question.getId())))
                    .toList());
            if (!canReadAnswers) {
                vo.getQuestions().forEach(this::stripAnswerForStudents);
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ExamQuestionDTO getById(Long id) {
        requirePermission("exam:question:list");
        return findDTOById(id);
    }

    private ExamQuestionDTO findDTOById(Long id) {
        List<QuestionRow> rows = examQuestionMapper.selectQuestionRowsByIds(List.of(id));
        if (rows.isEmpty()) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + id);
        }
        return toDTOs(rows).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public ExamPracticeQuestionDTO practiceView(Long id) {
        requirePermission("exam:practice");
        Long userId = currentUserId();
        if (userId == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "登录身份无效，无法查看题目");
        }
        QuestionRow question = examQuestionMapper.selectPracticeQuestion(
                id, userId, getUserOrgId(userId));
        if (question == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + id);
        }
        if (!Boolean.TRUE.equals(question.getIsOnline())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "题目未上线，无法查看练习内容");
        }
        if (!Boolean.TRUE.equals(question.getVisible())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权查看该题目");
        }
        return new ExamPracticeQuestionDTO(question.getId(), question.getTitle(), question.getName(),
                question.getQuestionType() != null ? question.getQuestionType() : "HANDS_ON",
                question.getDifficulty(), question.getScore(), question.getSuggestedDuration(),
                question.getChapterName());
    }

    @Override
    @Transactional
    public ExamQuestionDTO create(ExamQuestionCreateRequest request) {
        validateQuestionType(request.getQuestionType(), request.getReferenceAnswer(),
                request.getObjectiveContent());
        ExamQuestion entity = new ExamQuestion();
        entity.setTitle(request.getTitle());
        entity.setName(request.getName());
        entity.setReferenceAnswer(resolveReferenceAnswer(request.getQuestionType(),
                request.getReferenceAnswer()));
        entity.setQuestionType(normalizeQuestionType(request.getQuestionType()));
        entity.setObjectiveContent(request.getObjectiveContent());
        entity.setDifficulty(request.getDifficulty());
        entity.setScore(request.getScore());
        entity.setSuggestedDuration(request.getSuggestedDuration());
        entity.setIsOnline(request.getIsOnline() != null ? request.getIsOnline() : false);
        entity.setVisibleScope(
                request.getVisibleScope() != null ? request.getVisibleScope() : "PUBLIC");
        entity.setRecommendedGroupId(request.getRecommendedGroupId());
        entity.setChapterId(request.getChapterId());
        entity.setCreatedBy(currentUserId());
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());
        examQuestionMapper.insert(entity);

        // 处理组织关联
        saveOrgLinks(entity.getId(), request.getOrgIds());

        return findDTOById(entity.getId());
    }

    @Override
    @Transactional
    public ExamQuestionDTO update(Long id, ExamQuestionUpdateRequest request) {
        ExamQuestion existing = findById(id);
        if (request.getTitle() != null) {
            existing.setTitle(request.getTitle());
        }
        if (request.getName() != null) {
            existing.setName(request.getName());
        }
        if (request.getReferenceAnswer() != null) {
            existing.setReferenceAnswer(request.getReferenceAnswer());
        }
        // P1-4：补题型/客观题内容更新分支（原实现漏更新导致无法编辑）
        if (request.getQuestionType() != null) {
            existing.setQuestionType(normalizeQuestionType(request.getQuestionType()));
        }
        if (request.getObjectiveContent() != null) {
            existing.setObjectiveContent(request.getObjectiveContent());
        }
        if (request.getDifficulty() != null) {
            existing.setDifficulty(request.getDifficulty());
        }
        if (request.getScore() != null) {
            existing.setScore(request.getScore());
        }
        if (request.getSuggestedDuration() != null) {
            existing.setSuggestedDuration(request.getSuggestedDuration());
        }
        if (request.getIsOnline() != null) {
            existing.setIsOnline(request.getIsOnline());
        }
        if (request.getVisibleScope() != null) {
            existing.setVisibleScope(request.getVisibleScope());
        }
        if (request.getRecommendedGroupId() != null) {
            existing.setRecommendedGroupId(request.getRecommendedGroupId());
        }
        // chapterId：前端表单始终携带该字段（值或 null），直接覆盖以支持取消关联
        existing.setChapterId(request.getChapterId());

        // P1-4：以合并后的最终值做题型内容完整性校验（仅当本次请求触及题型相关字段，
        // 避免历史遗留数据在改标题等无关字段时被误拦）
        String effectiveType = normalizeQuestionType(existing.getQuestionType());
        existing.setQuestionType(effectiveType);
        boolean typeRelated = request.getQuestionType() != null
                || request.getReferenceAnswer() != null
                || request.getObjectiveContent() != null;
        if (typeRelated) {
            // OBJECTIVE 的 reference_answer 列 NOT NULL，缺省填空字符串
            if ("OBJECTIVE".equals(effectiveType) && existing.getReferenceAnswer() == null) {
                existing.setReferenceAnswer("");
            }
            validateQuestionType(effectiveType, existing.getReferenceAnswer(),
                    existing.getObjectiveContent());
        }

        existing.setUpdatedAt(LocalDateTime.now());
        examQuestionMapper.updateById(existing);

        // 处理组织关联（仅当 orgIds 传入时更新）
        if (request.getOrgIds() != null) {
            saveOrgLinks(id, request.getOrgIds());
        }

        return findDTOById(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        if (examQuestionMapper.selectById(id) == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + id);
        }
        // QBK-06（P1）：已被试卷引用的题目禁止删除（快照保历史成绩，引用本身必须可追溯）
        Long refCount = examQuestionRefMapper.selectCount(
                new QueryWrapper<ExamQuestionRef>().eq("question_id", id));
        if (refCount != null && refCount > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "题目已被 " + refCount + " 张试卷引用，禁止删除；可先在试卷中移除该题目");
        }
        // 删除组织关联
        examQuestionOrgMapper.delete(
                new QueryWrapper<ExamQuestionOrg>().eq("exam_question_id", id));
        examQuestionMapper.deleteById(id);
    }

    @Override
    @Transactional
    public void online(Long id) {
        ExamQuestion existing = findById(id);
        existing.setIsOnline(true);
        existing.setUpdatedAt(LocalDateTime.now());
        examQuestionMapper.updateById(existing);
    }

    @Override
    @Transactional
    public void offline(Long id) {
        ExamQuestion existing = findById(id);
        existing.setIsOnline(false);
        existing.setUpdatedAt(LocalDateTime.now());
        examQuestionMapper.updateById(existing);
    }

    // ======================== private helpers ========================

    /** V11：题型归一化（空/未知 → HANDS_ON，兼容历史数据）。 */
    private String normalizeQuestionType(String questionType) {
        return "OBJECTIVE".equals(questionType) ? "OBJECTIVE" : "HANDS_ON";
    }

    /**
     * V11：题型内容完整性校验（QBK-02/03）。
     * HANDS_ON 需参考答案；OBJECTIVE 需客观题内容（JSON，含非空 correctKeys 与 options）。
     */
    private void validateQuestionType(String questionType, String referenceAnswer,
                                      String objectiveContent) {
        if ("OBJECTIVE".equals(questionType)) {
            if (objectiveContent == null || objectiveContent.isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "客观题必须填写题目内容（题干/选项/正确答案）");
            }
            try {
                com.fasterxml.jackson.databind.JsonNode node =
                        new com.fasterxml.jackson.databind.ObjectMapper().readTree(objectiveContent);
                com.fasterxml.jackson.databind.JsonNode correctKeys = node.get("correctKeys");
                com.fasterxml.jackson.databind.JsonNode options = node.get("options");
                if (correctKeys == null || !correctKeys.isArray() || correctKeys.isEmpty()
                        || options == null || !options.isArray() || options.isEmpty()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "客观题内容需包含非空的 options（选项）与 correctKeys（正确答案）");
                }
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "客观题内容不是合法的 JSON");
            }
        } else if (referenceAnswer == null || referenceAnswer.isBlank()) {
            // 上机题必须有参考答案（评分依据）
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "上机操作题必须填写参考答案");
        }
    }

    /** V11：OBJECTIVE 题参考答案列 NOT NULL，缺省填空字符串。 */
    private String resolveReferenceAnswer(String questionType, String referenceAnswer) {
        if ("OBJECTIVE".equals(questionType)) {
            return referenceAnswer != null ? referenceAnswer : "";
        }
        return referenceAnswer;
    }

    private void saveOrgLinks(Long questionId, List<Long> orgIds) {
        // 先删后插
        examQuestionOrgMapper.delete(
                new QueryWrapper<ExamQuestionOrg>().eq("exam_question_id", questionId));
        if (orgIds != null && !orgIds.isEmpty()) {
            for (Long orgId : orgIds) {
                ExamQuestionOrg link = new ExamQuestionOrg();
                link.setExamQuestionId(questionId);
                link.setOrgId(orgId);
                examQuestionOrgMapper.insert(link);
            }
        }
    }

    private ExamQuestion findById(Long id) {
        ExamQuestion entity = examQuestionMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + id);
        }
        return entity;
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景
        }
        return null;
    }

    /** 获取当前用户的 organization_id */
    private Long getUserOrgId(Long userId) {
        if (userId == null) {
            return null;
        }
        User user = userMapper.selectById(userId);
        return user == null ? null : user.getOrgId();
    }

    /** 当前结果集批量补充组织 ID；大批量列表按 500 个 ID 分段，避免逐题 N+1。 */
    private Map<Long, List<Long>> loadOrgIds(List<QuestionRow> rows) {
        Map<Long, List<Long>> result = new HashMap<>();
        List<Long> ids = rows.stream().map(QuestionRow::getId).distinct().toList();
        for (int start = 0; start < ids.size(); start += ENRICH_BATCH_SIZE) {
            List<Long> batch = ids.subList(start, Math.min(start + ENRICH_BATCH_SIZE, ids.size()));
            examQuestionMapper.selectOrgsByQuestionIds(batch).forEach(org ->
                    result.computeIfAbsent(org.getQuestionId(), ignored -> new ArrayList<>()).add(org.getOrgId()));
        }
        return result;
    }

    private List<ExamQuestionDTO> toDTOs(List<QuestionRow> rows) {
        Map<Long, List<Long>> orgIds = loadOrgIds(rows);
        return rows.stream().map(row -> toDTO(row, orgIds.get(row.getId()))).toList();
    }

    private ExamQuestionDTO toDTO(QuestionRow row, List<Long> orgIds) {
        ExamQuestionDTO dto = new ExamQuestionDTO();
        dto.setId(row.getId());
        dto.setTitle(row.getTitle());
        dto.setName(row.getName());
        dto.setReferenceAnswer(row.getReferenceAnswer());
        dto.setQuestionType(row.getQuestionType() != null ? row.getQuestionType() : "HANDS_ON");
        dto.setObjectiveContent(row.getObjectiveContent());
        dto.setDifficulty(row.getDifficulty());
        dto.setScore(row.getScore());
        dto.setSuggestedDuration(row.getSuggestedDuration());
        dto.setIsOnline(row.getIsOnline());
        dto.setVisibleScope(row.getVisibleScope());
        dto.setOrgIds(orgIds == null || orgIds.isEmpty() ? null : orgIds);
        dto.setRecommendedGroupId(row.getRecommendedGroupId());
        dto.setChapterId(row.getChapterId());
        dto.setChapterName(row.getChapterName());
        dto.setCreatedBy(row.getCreatedBy());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }
}
