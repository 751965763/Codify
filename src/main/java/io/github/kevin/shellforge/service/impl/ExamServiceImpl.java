package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.entity.Exam;
import io.github.kevin.shellforge.entity.ExamHost;
import io.github.kevin.shellforge.entity.ExamOrg;
import io.github.kevin.shellforge.entity.ExamQuestion;
import io.github.kevin.shellforge.entity.ExamQuestionRef;
import io.github.kevin.shellforge.entity.ExamSession;
import io.github.kevin.shellforge.entity.Organization;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.mapper.ExamHostMapper;
import io.github.kevin.shellforge.mapper.ExamMapper;
import io.github.kevin.shellforge.mapper.ExamOrgMapper;
import io.github.kevin.shellforge.mapper.ExamQuestionMapper;
import io.github.kevin.shellforge.mapper.ExamQuestionRefMapper;
import io.github.kevin.shellforge.mapper.ExamSessionMapper;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.mapper.OrganizationMapper;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.service.ExamService;
import io.github.kevin.shellforge.web.dto.ExamDTO;
import io.github.kevin.shellforge.web.dto.ExamPublishRequest;
import io.github.kevin.shellforge.web.dto.ExamQuestionRefDTO;
import io.github.kevin.shellforge.web.dto.ExamQuestionRefItemRequest;
import io.github.kevin.shellforge.web.dto.ExamSaveRequest;
import io.github.kevin.shellforge.web.vo.ExamVO;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 上机考试（试卷）业务服务实现。
 *
 * <p>要点：
 * <ul>
 *   <li>组卷时把题目 title/name/题型/参考答案/客观题内容<b>快照</b>进 exam_question_ref.snapshot，
 *       历史成绩永远可追溯（PRD 待确认 #7）；</li>
 *   <li>发布 = exam_org 多选集合（组织扁平单级，不做子树）+ exam_host 可选主机范围
 *       （为空 = 学生自选 + 留痕）；</li>
 *   <li>学生列表状态机由服务器时间计算（EXA-01），不依赖客户端。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamServiceImpl implements ExamService {

    private final ExamMapper examMapper;
    private final ExamQuestionRefMapper examQuestionRefMapper;
    private final ExamOrgMapper examOrgMapper;
    private final ExamHostMapper examHostMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final ExamSessionMapper examSessionMapper;
    private final UserMapper userMapper;
    private final OrganizationMapper organizationMapper;
    // P2-10：发布时校验主机存在性
    private final HostMapper hostMapper;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_WITHDRAWN = "WITHDRAWN";

    // ==================== 教师端 CRUD ====================

    @Override
    @Transactional
    public ExamDTO create(ExamSaveRequest request) {
        validateTimeWindow(request);
        Exam exam = new Exam();
        exam.setName(request.getName());
        exam.setDescription(request.getDescription());
        exam.setStartTime(request.getStartTime());
        exam.setEndTime(request.getEndTime());
        exam.setDurationMin(request.getDurationMin());
        exam.setStatus(STATUS_DRAFT);
        exam.setTotalScore(0);
        exam.setAllowReconnect(request.getAllowReconnect() != null ? request.getAllowReconnect() : true);
        exam.setCreatedBy(currentUserId());
        exam.setCreatedAt(LocalDateTime.now());
        exam.setUpdatedAt(LocalDateTime.now());
        examMapper.insert(exam);
        return toDTO(exam);
    }

    @Override
    @Transactional
    public ExamDTO update(Long id, ExamSaveRequest request) {
        Exam exam = findById(id);
        validateTimeWindow(request);
        exam.setName(request.getName());
        exam.setDescription(request.getDescription());
        exam.setStartTime(request.getStartTime());
        exam.setEndTime(request.getEndTime());
        exam.setDurationMin(request.getDurationMin());
        if (request.getAllowReconnect() != null) {
            exam.setAllowReconnect(request.getAllowReconnect());
        }
        exam.setUpdatedAt(LocalDateTime.now());
        examMapper.updateById(exam);
        return toDTO(exam);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Exam exam = findById(id);
        if (!STATUS_DRAFT.equals(exam.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅草稿状态的试卷可删除");
        }
        examQuestionRefMapper.delete(new QueryWrapper<ExamQuestionRef>().eq("exam_id", id));
        examOrgMapper.delete(new QueryWrapper<ExamOrg>().eq("exam_id", id));
        examHostMapper.delete(new QueryWrapper<ExamHost>().eq("exam_id", id));
        examMapper.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ExamDTO getById(Long id) {
        return toDTO(findById(id));
    }

    @Override
    @Transactional(readOnly = true)
    public IPage<ExamDTO> page(String keyword, String status, long current, long size) {
        QueryWrapper<Exam> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like("name", keyword);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("id");
        Page<Exam> page = examMapper.selectPage(new Page<>(current, size), wrapper);
        return page.convert(this::toDTO);
    }

    // ==================== 组卷 / 发布 / 撤回 ====================

    @Override
    @Transactional
    public ExamDTO saveQuestions(Long examId, List<ExamQuestionRefItemRequest> items) {
        Exam exam = findById(examId);
        requireDraft(exam, "仅草稿状态的试卷可编辑题目");

        List<ExamQuestionRefItemRequest> safeItems = items != null ? items : List.of();
        if (safeItems.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "试卷至少需要一道题目");
        }

        // 全量覆盖：先删后插
        examQuestionRefMapper.delete(new QueryWrapper<ExamQuestionRef>().eq("exam_id", examId));

        int total = 0;
        int sort = 0;
        for (ExamQuestionRefItemRequest item : safeItems) {
            ExamQuestion question = examQuestionMapper.selectById(item.getQuestionId());
            if (question == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + item.getQuestionId());
            }
            ExamQuestionRef ref = new ExamQuestionRef();
            ref.setExamId(examId);
            ref.setQuestionId(item.getQuestionId());
            ref.setSortNo(item.getSortNo() != null ? item.getSortNo() : ++sort);
            ref.setScore(item.getScore());
            ref.setSnapshot(buildSnapshot(question));
            examQuestionRefMapper.insert(ref);
            total += item.getScore();
        }

        // 重算总分（EXM-03）
        exam.setTotalScore(total);
        exam.setUpdatedAt(LocalDateTime.now());
        examMapper.updateById(exam);
        return toDTO(exam);
    }

    @Override
    @Transactional
    public ExamDTO publish(Long id, ExamPublishRequest request) {
        Exam exam = findById(id);
        if (!STATUS_DRAFT.equals(exam.getStatus()) && !STATUS_WITHDRAWN.equals(exam.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅草稿/已撤回状态的试卷可发布");
        }
        if (exam.getTotalScore() == null || exam.getTotalScore() <= 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "试卷总分为 0，请先保存题目再发布");
        }
        List<Long> orgIds = request != null ? request.getOrgIds() : null;
        if (orgIds == null || orgIds.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "发布组织不能为空（至少选择一个组织）");
        }

        // 组织范围：先删后插（组织扁平单级，多选集合）
        examOrgMapper.delete(new QueryWrapper<ExamOrg>().eq("exam_id", id));
        for (Long orgId : orgIds.stream().filter(Objects::nonNull).distinct().toList()) {
            if (organizationMapper.selectById(orgId) == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "组织不存在: " + orgId);
            }
            ExamOrg link = new ExamOrg();
            link.setExamId(id);
            link.setOrgId(orgId);
            examOrgMapper.insert(link);
        }

        // 主机范围：为空 = 学生自选主机并留痕；P2-10：hostIds 存在性校验（对齐 orgIds）
        examHostMapper.delete(new QueryWrapper<ExamHost>().eq("exam_id", id));
        List<Long> hostIds = request.getHostIds();
        if (hostIds != null) {
            for (Long hostId : hostIds.stream().filter(Objects::nonNull).distinct().toList()) {
                if (hostMapper.selectById(hostId) == null) {
                    throw new BusinessException(ApiCode.NOT_FOUND, "主机不存在: " + hostId);
                }
                ExamHost link = new ExamHost();
                link.setExamId(id);
                link.setHostId(hostId);
                examHostMapper.insert(link);
            }
        }

        exam.setStatus(STATUS_PUBLISHED);
        exam.setUpdatedAt(LocalDateTime.now());
        examMapper.updateById(exam);
        log.info("考试发布成功：examId={}, orgIds={}, hostIds={}", id, orgIds, hostIds);
        return toDTO(exam);
    }

    @Override
    @Transactional
    public ExamDTO withdraw(Long id) {
        Exam exam = findById(id);
        if (!STATUS_PUBLISHED.equals(exam.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅已发布状态的考试可撤回");
        }
        exam.setStatus(STATUS_WITHDRAWN);
        exam.setUpdatedAt(LocalDateTime.now());
        examMapper.updateById(exam);
        return toDTO(exam);
    }

    // ==================== 学生端 ====================

    @Override
    @Transactional(readOnly = true)
    public List<ExamVO> listForStudent() {
        Long userId = currentUserId();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null || user.getOrgId() == null) {
            return List.of();
        }

        // 本人组织已发布的考试
        List<ExamOrg> links = examOrgMapper.selectList(
                new QueryWrapper<ExamOrg>().eq("org_id", user.getOrgId()));
        if (links.isEmpty()) {
            return List.of();
        }
        List<Long> examIds = links.stream().map(ExamOrg::getExamId).distinct().toList();
        List<Exam> exams = examMapper.selectList(new QueryWrapper<Exam>()
                .eq("status", STATUS_PUBLISHED)
                .in("id", examIds)
                .orderByDesc("start_time"));

        LocalDateTime now = LocalDateTime.now();
        List<ExamVO> result = new ArrayList<>();
        for (Exam exam : exams) {
            ExamVO vo = new ExamVO();
            vo.setId(exam.getId());
            vo.setName(exam.getName());
            vo.setDescription(exam.getDescription());
            vo.setStartTime(exam.getStartTime());
            vo.setEndTime(exam.getEndTime());
            vo.setDurationMin(exam.getDurationMin());
            vo.setTotalScore(exam.getTotalScore());
            vo.setExamStatus(computeExamStatus(exam, now));

            // 本人 session 摘要
            ExamSession session = examSessionMapper.selectOne(new QueryWrapper<ExamSession>()
                    .eq("exam_id", exam.getId())
                    .eq("user_id", userId)
                    .last("LIMIT 1"));
            if (session != null) {
                vo.setMySessionId(session.getId());
                vo.setMySessionStatus(session.getStatus());
                vo.setMyTotalScore(session.getTotalScore());
                vo.setMyReviewStatus(session.getReviewStatus());
            }
            result.add(vo);
        }
        return result;
    }

    // ==================== 私有方法 ====================

    private Exam findById(Long id) {
        Exam exam = examMapper.selectById(id);
        if (exam == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试不存在: " + id);
        }
        return exam;
    }

    private void requireDraft(Exam exam, String message) {
        if (!STATUS_DRAFT.equals(exam.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, message);
        }
    }

    private void validateTimeWindow(ExamSaveRequest request) {
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试开始/结束时间不能为空");
        }
        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试开始时间必须早于结束时间");
        }
        if (request.getDurationMin() == null || request.getDurationMin() <= 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试时长必须大于 0 分钟");
        }
    }

    /** 组卷快照：{title,name,questionType,referenceAnswer?,objectiveContent?}。 */
    private String buildSnapshot(ExamQuestion question) {
        try {
            Map<String, Object> snapshot = new HashMap<>();
            snapshot.put("title", question.getTitle());
            snapshot.put("name", question.getName());
            snapshot.put("questionType",
                    question.getQuestionType() != null ? question.getQuestionType() : "HANDS_ON");
            snapshot.put("referenceAnswer", question.getReferenceAnswer());
            snapshot.put("objectiveContent", question.getObjectiveContent());
            return OBJECT_MAPPER.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.warn("生成题目快照失败，questionId={}", question.getId(), e);
            return "{}";
        }
    }

    /** 考试状态机（服务器时间计算）：NOT_STARTED / IN_PROGRESS / ENDED。 */
    private String computeExamStatus(Exam exam, LocalDateTime now) {
        if (now.isBefore(exam.getStartTime())) {
            return "NOT_STARTED";
        }
        if (now.isAfter(exam.getEndTime())) {
            return "ENDED";
        }
        return "IN_PROGRESS";
    }

    private ExamDTO toDTO(Exam exam) {
        ExamDTO dto = new ExamDTO();
        dto.setId(exam.getId());
        dto.setName(exam.getName());
        dto.setDescription(exam.getDescription());
        dto.setStartTime(exam.getStartTime());
        dto.setEndTime(exam.getEndTime());
        dto.setDurationMin(exam.getDurationMin());
        dto.setStatus(exam.getStatus());
        dto.setTotalScore(exam.getTotalScore());
        dto.setAllowReconnect(exam.getAllowReconnect());
        dto.setCreatedBy(exam.getCreatedBy());
        dto.setCreatedAt(exam.getCreatedAt());
        dto.setUpdatedAt(exam.getUpdatedAt());

        // 回填创建人
        if (exam.getCreatedBy() != null) {
            User creator = userMapper.selectById(exam.getCreatedBy());
            if (creator != null) {
                dto.setCreatedByName(creator.getNickname() != null
                        ? creator.getNickname() : creator.getUsername());
            }
        }

        // 回填发布组织
        List<ExamOrg> orgLinks = examOrgMapper.selectList(
                new QueryWrapper<ExamOrg>().eq("exam_id", exam.getId()).orderByAsc("id"));
        if (!orgLinks.isEmpty()) {
            List<Long> orgIds = orgLinks.stream().map(ExamOrg::getOrgId).toList();
            dto.setOrgIds(orgIds);
            List<String> orgNames = new ArrayList<>();
            for (Long orgId : orgIds) {
                Organization org = organizationMapper.selectById(orgId);
                orgNames.add(org != null ? org.getName() : ("组织#" + orgId));
            }
            dto.setOrgNames(orgNames);
        }

        // 回填主机范围
        List<ExamHost> hostLinks = examHostMapper.selectList(
                new QueryWrapper<ExamHost>().eq("exam_id", exam.getId()));
        if (!hostLinks.isEmpty()) {
            dto.setHostIds(hostLinks.stream().map(ExamHost::getHostId).toList());
        }

        // 回填卷面题目（按 sortNo 升序）
        List<ExamQuestionRef> refs = examQuestionRefMapper.selectList(
                new QueryWrapper<ExamQuestionRef>()
                        .eq("exam_id", exam.getId())
                        .orderByAsc("sort_no"));
        List<ExamQuestionRefDTO> refDTOs = new ArrayList<>();
        for (ExamQuestionRef ref : refs) {
            ExamQuestionRefDTO refDTO = new ExamQuestionRefDTO();
            refDTO.setId(ref.getId());
            refDTO.setExamId(ref.getExamId());
            refDTO.setQuestionId(ref.getQuestionId());
            refDTO.setSortNo(ref.getSortNo());
            refDTO.setScore(ref.getScore());
            refDTO.setSnapshot(ref.getSnapshot());
            ExamQuestion question = examQuestionMapper.selectById(ref.getQuestionId());
            if (question != null) {
                refDTO.setQuestionName(question.getName());
                refDTO.setQuestionTitle(question.getTitle());
                refDTO.setQuestionType(question.getQuestionType() != null
                        ? question.getQuestionType() : "HANDS_ON");
                refDTO.setQuestionDifficulty(question.getDifficulty());
            }
            refDTOs.add(refDTO);
        }
        dto.setQuestionRefs(refDTOs);
        return dto;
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
}
