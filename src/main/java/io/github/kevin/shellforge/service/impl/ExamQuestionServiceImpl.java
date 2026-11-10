package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.entity.Chapter;
import io.github.kevin.shellforge.entity.ExamQuestion;
import io.github.kevin.shellforge.entity.ExamQuestionOrg;
import io.github.kevin.shellforge.entity.ExamQuestionRef;
import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.mapper.ChapterMapper;
import io.github.kevin.shellforge.mapper.ExamQuestionMapper;
import io.github.kevin.shellforge.mapper.ExamQuestionOrgMapper;
import io.github.kevin.shellforge.mapper.ExamQuestionRefMapper;
import io.github.kevin.shellforge.mapper.ExamRecordMapper;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.service.ExamQuestionService;
import io.github.kevin.shellforge.web.vo.ExamChapterVO;
import io.github.kevin.shellforge.web.dto.ExamQuestionCreateRequest;
import io.github.kevin.shellforge.web.dto.ExamQuestionDTO;
import io.github.kevin.shellforge.web.dto.ExamQuestionUpdateRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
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
    private final ChapterMapper chapterMapper;
    private final ExamRecordMapper examRecordMapper;
    // V11 新增：题目被试卷引用校验（QBK-06 删除保护）
    private final ExamQuestionRefMapper examQuestionRefMapper;

    @Override
    @Transactional(readOnly = true)
    public IPage<ExamQuestionDTO> page(
            String keyword, String difficulty, Boolean isOnline, Long chapterId,
            String questionType, long current, long size) {
        QueryWrapper<ExamQuestion> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like("title", keyword);
        }
        if (difficulty != null && !difficulty.isBlank()) {
            wrapper.eq("difficulty", difficulty);
        }
        if (isOnline != null) {
            wrapper.eq("is_online", isOnline ? 1 : 0);
        }
        if (chapterId != null) {
            wrapper.eq("chapter_id", chapterId);
        }
        // V11 新增：题目类型筛选（QBK-02）
        if (questionType != null && !questionType.isBlank()) {
            wrapper.eq("question_type", questionType);
        }
        wrapper.orderByDesc("id");
        Page<ExamQuestion> page = examQuestionMapper.selectPage(
                new Page<>(current, size), wrapper);
        return page.convert(this::toDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamQuestionDTO> listOnline() {
        // 查询所有已上线题目
        List<ExamQuestion> allOnline = examQuestionMapper.selectList(
                new QueryWrapper<ExamQuestion>().eq("is_online", 1).orderByDesc("id"));

        // 按 visibleScope 过滤
        Long userId = currentUserId();
        Long userOrgId = getUserOrgId(userId);

        List<ExamQuestionDTO> result = new ArrayList<>();
        for (ExamQuestion eq : allOnline) {
            String scope = eq.getVisibleScope() == null ? "PUBLIC" : eq.getVisibleScope();
            if ("PUBLIC".equals(scope)) {
                result.add(toDTO(eq));
            } else if ("ORGANIZATION".equals(scope)) {
                // 检查当前用户所属组织是否在可见组织列表中
                if (userOrgId != null) {
                    Long count = examQuestionOrgMapper.selectCount(
                            new QueryWrapper<ExamQuestionOrg>()
                                    .eq("exam_question_id", eq.getId())
                                    .eq("org_id", userOrgId));
                    if (count != null && count > 0) {
                        result.add(toDTO(eq));
                    }
                }
            } else if ("PRIVATE".equals(scope)) {
                // 仅创建者可见
                if (userId != null && userId.equals(eq.getCreatedBy())) {
                    result.add(toDTO(eq));
                }
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamChapterVO> listOnlineByChapter() {
        // 1. 查所有启用章节（按 sort 升序）
        List<Chapter> chapters = chapterMapper.selectList(
                new QueryWrapper<Chapter>().eq("status", 1).orderByAsc("sort").orderByAsc("id"));

        // 2. 查所有已上线题目（应用 visibleScope 过滤，复用 listOnline 逻辑）
        List<ExamQuestionDTO> allOnline = listOnline();

        // 3. 按 chapterId 分组
        Map<Long, List<ExamQuestionDTO>> byChapter = allOnline.stream()
                .collect(Collectors.groupingBy(eq -> eq.getChapterId() != null ? eq.getChapterId() : 0L));

        // 4. 查当前用户已 GRADED 的题目ID集合
        Long userId = currentUserId();
        Set<Long> gradedQuestionIds = getGradedQuestionIds(userId,
                allOnline.stream().map(ExamQuestionDTO::getId).toList());

        // 5. 构建章节 VO 列表（按 sort 顺序）
        List<ExamChapterVO> result = new ArrayList<>();
        for (Chapter chapter : chapters) {
            List<ExamQuestionDTO> chapterQuestions = byChapter.getOrDefault(chapter.getId(), List.of());
            ExamChapterVO vo = buildChapterVO(chapter.getId(), chapter.getName(), chapter.getSort(),
                    chapterQuestions, gradedQuestionIds);
            result.add(vo);
        }

        // 6. 派生解锁状态：第1章恒解锁；第N章解锁⟺第N-1章有题目且全部已完成
        for (int i = 0; i < result.size(); i++) {
            if (i == 0) {
                result.get(i).setUnlocked(true);
            } else {
                ExamChapterVO prev = result.get(i - 1);
                boolean unlocked = prev.getTotalQuestions() != null
                        && prev.getTotalQuestions() > 0
                        && prev.getTotalQuestions().equals(prev.getCompletedQuestions());
                result.get(i).setUnlocked(unlocked);
            }
        }

        // 7. 未分类组：所有未被"启用章节"收纳的在线题目（含 chapterId=null 与指向未启用/不存在章节的），
        //    恒解锁，追加在最后。避免题目因指向未启用/不存在章节而被分组逻辑丢弃。
        Set<Long> absorbedIds = new HashSet<>();
        for (Chapter chapter : chapters) {
            List<ExamQuestionDTO> lst = byChapter.getOrDefault(chapter.getId(), List.of());
            for (ExamQuestionDTO q : lst) {
                absorbedIds.add(q.getId());
            }
        }
        List<ExamQuestionDTO> unclassified = allOnline.stream()
                .filter(q -> !absorbedIds.contains(q.getId()))
                .collect(Collectors.toList());
        if (!unclassified.isEmpty()) {
            ExamChapterVO unclassifiedVO = buildChapterVO(null, "未分类", Integer.MAX_VALUE,
                    unclassified, gradedQuestionIds);
            unclassifiedVO.setUnlocked(true);
            result.add(unclassifiedVO);
        }

        return result;
    }

    /** 构建 ExamChapterVO（不含解锁状态，解锁状态由调用方派生）。 */
    private ExamChapterVO buildChapterVO(Long chapterId, String chapterName, Integer sort,
                                         List<ExamQuestionDTO> questions, Set<Long> gradedQuestionIds) {
        ExamChapterVO vo = new ExamChapterVO();
        vo.setChapterId(chapterId);
        vo.setChapterName(chapterName);
        vo.setSort(sort);
        vo.setTotalQuestions(questions.size());
        int completed = (int) questions.stream()
                .filter(q -> gradedQuestionIds.contains(q.getId()))
                .count();
        vo.setCompletedQuestions(completed);
        vo.setQuestions(questions);
        vo.setUnlocked(false); // 默认锁定，由调用方派生
        return vo;
    }

    /** 查询用户在指定题目集合中有 GRADED 记录的 questionId 集合。 */
    private Set<Long> getGradedQuestionIds(Long userId, List<Long> questionIds) {
        if (userId == null || questionIds == null || questionIds.isEmpty()) {
            return new HashSet<>();
        }
        return examRecordMapper.selectList(new QueryWrapper<ExamRecord>()
                        .eq("user_id", userId)
                        .eq("status", "GRADED")
                        .in("question_id", questionIds))
                .stream()
                .map(ExamRecord::getQuestionId)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional(readOnly = true)
    public ExamQuestionDTO getById(Long id) {
        return toDTO(findById(id));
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

        return toDTO(entity);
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

        return toDTO(existing);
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

    private ExamQuestionDTO toDTO(ExamQuestion entity) {
        ExamQuestionDTO dto = new ExamQuestionDTO();
        dto.setId(entity.getId());
        dto.setTitle(entity.getTitle());
        dto.setName(entity.getName());
        dto.setReferenceAnswer(entity.getReferenceAnswer());
        dto.setQuestionType(entity.getQuestionType() != null ? entity.getQuestionType() : "HANDS_ON");
        dto.setObjectiveContent(entity.getObjectiveContent());
        dto.setDifficulty(entity.getDifficulty());
        dto.setScore(entity.getScore());
        dto.setSuggestedDuration(entity.getSuggestedDuration());
        dto.setIsOnline(entity.getIsOnline());
        dto.setVisibleScope(entity.getVisibleScope());
        dto.setRecommendedGroupId(entity.getRecommendedGroupId());
        dto.setChapterId(entity.getChapterId());
        dto.setCreatedBy(entity.getCreatedBy());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());

        // 回填 chapterName
        if (entity.getChapterId() != null) {
            Chapter chapter = chapterMapper.selectById(entity.getChapterId());
            if (chapter != null) {
                dto.setChapterName(chapter.getName());
            }
        }

        // 回填 orgIds
        List<Long> orgIdList = examQuestionOrgMapper
                .selectList(new QueryWrapper<ExamQuestionOrg>()
                        .eq("exam_question_id", entity.getId()))
                .stream()
                .map(ExamQuestionOrg::getOrgId)
                .toList();
        dto.setOrgIds(orgIdList.isEmpty() ? null : orgIdList);

        return dto;
    }
}
