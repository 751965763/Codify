package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.enums.ExamStatus;
import io.github.kevin.codify.entity.Exam;
import io.github.kevin.codify.entity.ExamAnswer;
import io.github.kevin.codify.entity.ExamOrg;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamQuestionRef;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.ExamSession;
import io.github.kevin.codify.entity.Organization;
import io.github.kevin.codify.entity.ScoreAdjustLog;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamAnswerMapper;
import io.github.kevin.codify.mapper.ExamMapper;
import io.github.kevin.codify.mapper.ExamOrgMapper;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamQuestionRefMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.ExamSessionMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.ScoreAdjustLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.ExamSessionService;
import io.github.kevin.codify.service.event.ExamSubmittedEvent;
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import io.github.kevin.codify.web.dto.resp.ExamAnswerDTO;
import io.github.kevin.codify.web.dto.req.ExamAnswerSaveRequest;
import io.github.kevin.codify.web.dto.req.ExamReviewRequest;
import io.github.kevin.codify.web.dto.resp.ExamSessionDTO;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import io.github.kevin.codify.web.vo.ExamResultVO;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学生考试作答业务服务实现。
 *
 * <p>核心口径（主理人已拍板）：
 * <ul>
 *   <li>计时：enter 时 deadline = min(exam.end_time, enter_time + duration_min) 一次定死；</li>
 *   <li>成绩分离：考试分只写 exam_answer/exam_session.total_score，练习排名（SUM score）不受影响；</li>
 *   <li>上机题建议分：交卷时 gradeInternal 产出，写 auto_score 并作为 final_score 初值，教师批阅覆盖；</li>
 *   <li>超时兜底（R3）：enter/answer/submit 前检查 deadline，过期自动置 AUTO_SUBMITTED。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamSessionServiceImpl implements ExamSessionService {

    private final ExamSessionMapper examSessionMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final ExamQuestionRefMapper examQuestionRefMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final ExamMapper examMapper;
    private final ExamOrgMapper examOrgMapper;
    private final ExamRecordMapper examRecordMapper;
    private final ScoreAdjustLogMapper scoreAdjustLogMapper;
    private final UserMapper userMapper;
    private final OrganizationMapper organizationMapper;
    private final ExamGradeServiceInternal examGradeService;
    private final ApplicationEventPublisher eventPublisher;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String SESSION_ENTERED = "ENTERED";
    private static final String SESSION_SUBMITTED = "SUBMITTED";
    private static final String SESSION_AUTO_SUBMITTED = "AUTO_SUBMITTED";

    private static final String TYPE_HANDS_ON = "HANDS_ON";
    private static final String TYPE_OBJECTIVE = "OBJECTIVE";

    // ==================== 进入考试 ====================

    @Override
    @Transactional
    public ExamSessionDTO enter(Long examId, Long userId) {
        Exam exam = examMapper.selectById(examId);
        if (exam == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试不存在: " + examId);
        }
        if (!ExamStatus.PUBLISHED.getValue().equals(exam.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试未发布或已撤回");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(exam.getStartTime())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试尚未开始");
        }

        // 组织范围校验（扁平单级，精确匹配 exam_org 多选集合）
        User user = userMapper.selectById(userId);
        if (user == null || user.getOrgId() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "当前用户未归属任何组织，无法参加考试");
        }
        Long inScope = examOrgMapper.selectCount(new QueryWrapper<ExamOrg>()
                .eq("exam_id", examId).eq("org_id", user.getOrgId()));
        if (inScope == null || inScope == 0) {
            throw new BusinessException(ApiCode.FORBIDDEN, "该考试未发布到您所在的组织");
        }

        // 已有会话：恢复或拦截
        ExamSession existing = examSessionMapper.selectByExamAndUser(examId, userId, 1);
        if (existing != null) {
            if (SESSION_ENTERED.equals(existing.getStatus())) {
                // 超时兜底（R3）：过期自动交卷后拒绝恢复
                if (autoSubmitIfExpired(existing.getId())) {
                    return buildSessionDTO(examSessionMapper.selectById(existing.getId()), true);
                }
                return buildSessionDTO(existing, true);
            }
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "您已交卷，不能重复进入考试");
        }

        if (now.isAfter(exam.getEndTime())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试已结束");
        }

        // 计时口径（待确认 #3）：deadline = min(end_time, enter_time + duration_min)，一次定死
        LocalDateTime deadline = exam.getEndTime();
        LocalDateTime byDuration = now.plusMinutes(exam.getDurationMin());
        if (byDuration.isBefore(deadline)) {
            deadline = byDuration;
        }

        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setUserId(userId);
        session.setEnterTime(now);
        session.setDeadline(deadline);
        session.setStatus(SESSION_ENTERED);
        session.setReviewStatus("PENDING");
        examSessionMapper.insert(session);

        // 批量生成 exam_answer 行（按卷面顺序）
        List<ExamQuestionRef> refs = listRefs(examId);
        for (ExamQuestionRef ref : refs) {
            ExamAnswer answer = new ExamAnswer();
            answer.setSessionId(session.getId());
            answer.setQuestionRefId(ref.getId());
            answer.setQuestionType(resolveQuestionType(ref));
            answer.setStatus("UNANSWERED");
            examAnswerMapper.insert(answer);
        }

        ExamSession created = examSessionMapper.selectById(session.getId());
        return buildSessionDTO(created, true);
    }

    // ==================== 保存作答 ====================

    @Override
    @Transactional
    public void saveObjectiveAnswer(Long sessionId, Long answerId, List<String> selectedKeys,
                                    Long userId) {
        ExamSession session = requireActiveSession(sessionId, userId);
        if (session == null) {
            return;
        }
        ExamAnswer answer = requireAnswer(sessionId, answerId);
        if (!TYPE_OBJECTIVE.equals(answer.getQuestionType())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该题不是客观题");
        }
        try {
            Map<String, Object> content = new HashMap<>();
            content.put("selectedKeys", selectedKeys != null ? selectedKeys : List.of());
            answer.setAnswerContent(OBJECT_MAPPER.writeValueAsString(content));
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "作答内容序列化失败");
        }
        answer.setStatus("ANSWERED");
        examAnswerMapper.updateById(answer);
        touchSession(session);
    }

    @Override
    @Transactional
    public void saveHandsOnAnswer(Long sessionId, Long answerId, Long recordId,
                                  List<Long> hostIds, Long userId) {
        ExamSession session = requireActiveSession(sessionId, userId);
        if (session == null) {
            return;
        }
        ExamAnswer answer = requireAnswer(sessionId, answerId);
        if (!TYPE_HANDS_ON.equals(answer.getQuestionType())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该题不是上机操作题");
        }
        if (recordId != null) {
            // 作答凭证校验：exam_record 必须存在且属于当前用户
            ExamRecord record = examRecordMapper.selectById(recordId);
            if (record == null || !userId.equals(record.getUserId())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "作答凭证（练习记录）无效");
            }
            // P2-6：凭证必须属于卷面该题（record.question_id == ref.question_id），防跨题复用凭证
            ExamQuestionRef ref = examQuestionRefMapper.selectById(answer.getQuestionRefId());
            if (ref == null || ref.getQuestionId() == null
                    || !ref.getQuestionId().equals(record.getQuestionId())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "作答凭证与题目不匹配");
            }
            answer.setRecordId(recordId);
        }
        if (hostIds != null && !hostIds.isEmpty()) {
            // 主机留痕：与已有记录追加合并（EXA-04 / EXA-11 断线重连）
            Set<Long> merged = new HashSet<>();
            if (answer.getAnsweredHosts() != null && !answer.getAnsweredHosts().isBlank()) {
                try {
                    merged.addAll(OBJECT_MAPPER.readValue(answer.getAnsweredHosts(),
                            OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, Long.class)));
                } catch (Exception ignored) {
                    // 历史数据异常时从空集合开始
                }
            }
            merged.addAll(hostIds);
            try {
                answer.setAnsweredHosts(OBJECT_MAPPER.writeValueAsString(new ArrayList<>(merged)));
            } catch (Exception e) {
                throw new BusinessException(ApiCode.INTERNAL, "主机留痕序列化失败");
            }
        }
        answer.setStatus("ANSWERED");
        examAnswerMapper.updateById(answer);
        touchSession(session);
    }

    // ==================== 交卷 ====================

    @Override
    @Transactional
    public ExamSessionDTO submit(Long sessionId, Long userId, boolean auto) {
        ExamSession session = examSessionMapper.selectForUpdate(sessionId);
        if (session == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试会话不存在: " + sessionId);
        }
        if (userId != null && !userId.equals(session.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权操作他人答卷");
        }
        if (!SESSION_ENTERED.equals(session.getStatus())) {
            // P1-3：超时自动交卷后再次 submit → 幂等返回既有结果
            if (SESSION_AUTO_SUBMITTED.equals(session.getStatus())) {
                return buildSessionDTO(session, true);
            }
            // 重复交卷幂等拒绝
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "答卷已提交，请勿重复交卷");
        }

        LocalDateTime now = LocalDateTime.now();
        // P1-3（超时口径）：已过 deadline 的手动 submit 按 AUTO_SUBMITTED 计分
        // （不调用 autoSubmitIfExpired，避免 submit ↔ autoSubmitIfExpired 相互递归）
        boolean expired = session.getDeadline() != null && now.isAfter(session.getDeadline());
        boolean asAuto = auto || expired;

        // P2-9（竞态占位）：条件 UPDATE（WHERE status='ENTERED'）抢占提交权，
        // 占位成功者计分；失败者说明已被并发请求提交 → 幂等返回既有结果
        int claimed = examSessionMapper.update(null, new LambdaUpdateWrapper<ExamSession>()
                .eq(ExamSession::getId, sessionId)
                .eq(ExamSession::getStatus, SESSION_ENTERED)
                .set(ExamSession::getStatus, asAuto ? SESSION_AUTO_SUBMITTED : SESSION_SUBMITTED));
        if (claimed == 0) {
            log.info("交卷竞态：session 已被并发请求提交，幂等返回：sessionId={}", sessionId);
            return buildSessionDTO(examSessionMapper.selectById(sessionId), true);
        }
        // 占位成功后重读（status 已流转，后续按已提交继续计分）
        session = examSessionMapper.selectById(sessionId);

        List<ExamQuestionRef> refs = listRefs(session.getExamId());
        Map<Long, ExamQuestionRef> refMap = new HashMap<>();
        for (ExamQuestionRef ref : refs) {
            refMap.put(ref.getId(), ref);
        }
        List<ExamAnswer> answers = examAnswerMapper.selectList(
                new QueryWrapper<ExamAnswer>().eq("session_id", sessionId));

        int total = 0;
        for (ExamAnswer answer : answers) {
            ExamQuestionRef ref = refMap.get(answer.getQuestionRefId());
            int maxScore = ref != null && ref.getScore() != null ? ref.getScore() : 0;
            if (TYPE_OBJECTIVE.equals(answer.getQuestionType())) {
                // ① 客观题按 correctKeys 自动判分
                GradeResultDTO.ObjectiveGrade og = gradeObjective(answer, ref, maxScore);
                answer.setAutoScore(og.getScore());
                answer.setAutoDetail(og.getDetail());
                answer.setFinalScore(og.getScore());
                answer.setStatus("GRADED");
                examAnswerMapper.updateById(answer);
                if (og.getScore() != null) {
                    total += og.getScore();
                }
            } else if (TYPE_HANDS_ON.equals(answer.getQuestionType()) && answer.getRecordId() != null) {
                // ② 上机题对 recordId 对应 exam_record 逐题 gradeInternal 产出建议分
                ExamRecord record = examRecordMapper.selectById(answer.getRecordId());
                if (record != null) {
                    Integer suggested = null;
                    String detail = null;
                    try {
                        List<String> commands = examGradeService.loadActualCommandsForRecord(
                                record.getPracticeSessionId(), record.getUserId(), record.getHostId());
                        if (!commands.isEmpty()) {
                            GradeResultDTO result = examGradeService.gradeInternal(
                                    record.getId(), record.getQuestionId(), commands);
                            suggested = result.getScore();
                            detail = OBJECT_MAPPER.writeValueAsString(Map.of(
                                    "matched", result.getMatched(),
                                    "total", result.getTotal(),
                                    "rate", result.getRate(),
                                    "details", result.getDetails() != null
                                            ? result.getDetails() : List.of()));
                        }
                    } catch (BusinessException e) {
                        log.warn("交卷评分（上机题建议分）失败 answerId={}: {}", answer.getId(), e.getMessage());
                    } catch (Exception e) {
                        log.warn("交卷评分（上机题建议分）异常 answerId={}", answer.getId(), e);
                    }
                    answer.setAutoScore(suggested);
                    answer.setAutoDetail(detail);
                    // final_score 先取建议分，教师批阅覆盖
                    answer.setFinalScore(suggested);
                    examAnswerMapper.updateById(answer);
                    if (suggested != null) {
                        total += suggested;
                    }
                    // 成绩分离：exam_record 只标记提交状态，不写考试得分
                    record.setStatus("SUBMITTED");
                    record.setEndTime(now);
                    record.setExamAnswerId(answer.getId());
                    record.setUpdatedAt(now);
                    examRecordMapper.updateById(record);
                }
            }
            // 未作答 / 无凭证的上机题：auto/final 保持 NULL（教师批阅兜底）
        }

        // ③ 状态与总分（status 已由占位 UPDATE 流转，此处与其保持一致）
        session.setStatus(asAuto ? SESSION_AUTO_SUBMITTED : SESSION_SUBMITTED);
        session.setSubmitTime(now);
        session.setDurationSec((int) Duration.between(session.getEnterTime(), now).getSeconds());
        session.setTotalScore(total);
        session.setReviewStatus("PENDING");
        examSessionMapper.updateById(session);
        log.info("考试交卷完成：sessionId={}, examId={}, userId={}, auto={}, totalScore={}",
                sessionId, session.getExamId(), session.getUserId(), auto, total);
        eventPublisher.publishEvent(new ExamSubmittedEvent(sessionId, session.getUserId()));

        ExamSession updated = examSessionMapper.selectById(sessionId);
        return buildSessionDTO(updated, true);
    }

    @Override
    @Transactional(readOnly = true)
    public void validateTerminalAccess(Long sessionId, Long answerId, Long hostId, Long userId) {
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "考试终端会话无效");
        }
        if (!SESSION_ENTERED.equals(session.getStatus())
                || session.getDeadline() == null
                || !LocalDateTime.now().isBefore(session.getDeadline())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "考试已交卷或截止，不能连接终端");
        }
        ExamAnswer answer = requireAnswer(sessionId, answerId);
        if (!TYPE_HANDS_ON.equals(answer.getQuestionType())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "终端题目与考试答卷不匹配");
        }
        if (answer.getAnsweredHosts() != null && !answer.getAnsweredHosts().isBlank()) {
            try {
                List<Long> allowed = OBJECT_MAPPER.readValue(answer.getAnsweredHosts(),
                        OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, Long.class));
                if (!allowed.contains(hostId)) {
                    throw new BusinessException(ApiCode.FORBIDDEN, "终端主机与考试作答记录不匹配");
                }
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                throw new BusinessException(ApiCode.FORBIDDEN, "考试主机留痕无效");
            }
        }
    }

    @Override
    @Transactional
    public boolean autoSubmitIfExpired(Long sessionId) {
        ExamSession session = examSessionMapper.selectForUpdate(sessionId);
        if (session == null || !SESSION_ENTERED.equals(session.getStatus())) {
            return false;
        }
        if (session.getDeadline() == null || LocalDateTime.now().isBefore(session.getDeadline())) {
            return false;
        }
        log.info("考试超时自动交卷（R3 兜底）：sessionId={}", sessionId);
        try {
            submit(sessionId, session.getUserId(), true);
            return true;
        } catch (BusinessException e) {
            // 并发场景：已被其他请求提交
            log.warn("超时自动交卷失败（可能已提交）：sessionId={}, err={}", sessionId, e.getMessage());
            return false;
        }
    }

    // ==================== 批阅 ====================

    @Override
    @Transactional
    public ExamSessionDTO review(Long sessionId, ExamReviewRequest request, Long operatorId) {
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试会话不存在: " + sessionId);
        }
        if (SESSION_ENTERED.equals(session.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该学生尚未交卷，不能批阅");
        }
        // P1-2（越权修复）：非超管只能批阅本人组织学生的答卷
        checkSessionScope(session, operatorId);
        List<ExamReviewRequest.ReviewAnswerItem> items =
                request != null && request.getAnswers() != null ? request.getAnswers() : List.of();

        for (ExamReviewRequest.ReviewAnswerItem item : items) {
            ExamAnswer answer = requireAnswer(sessionId, item.getAnswerId());
            // P2-8：批阅分边界校验（0 ≤ manualScore ≤ 卷面该题满分）
            if (item.getManualScore() != null) {
                if (item.getManualScore() < 0) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR, "批阅分数不能为负数");
                }
                ExamQuestionRef ref = examQuestionRefMapper.selectById(answer.getQuestionRefId());
                if (ref != null && ref.getScore() != null
                        && item.getManualScore() > ref.getScore()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "批阅分数不能超过该题满分 " + ref.getScore());
                }
            }
            Integer oldFinal = answer.getFinalScore();
            answer.setManualScore(item.getManualScore());
            answer.setManualComment(item.getManualComment());
            // final_score 以教师批阅为准
            answer.setFinalScore(item.getManualScore());
            answer.setStatus("GRADED");
            examAnswerMapper.updateById(answer);

            // 改分留痕（append-only）
            ScoreAdjustLog logEntry = new ScoreAdjustLog();
            logEntry.setTargetType("EXAM_ANSWER");
            logEntry.setTargetId(answer.getId());
            logEntry.setOldScore(oldFinal);
            logEntry.setNewScore(item.getManualScore());
            logEntry.setComment(item.getManualComment());
            logEntry.setOperatorId(operatorId != null ? operatorId : 0L);
            logEntry.setCreatedAt(LocalDateTime.now());
            scoreAdjustLogMapper.insert(logEntry);
        }

        // 重算总分
        int total = 0;
        List<ExamAnswer> answers = examAnswerMapper.selectList(
                new QueryWrapper<ExamAnswer>().eq("session_id", sessionId));
        boolean allGraded = true;
        for (ExamAnswer answer : answers) {
            if (answer.getFinalScore() != null) {
                total += answer.getFinalScore();
            }
            boolean processed = "GRADED".equals(answer.getStatus())
                    || (TYPE_OBJECTIVE.equals(answer.getQuestionType())
                        && answer.getAutoScore() != null);
            if (!processed) {
                allGraded = false;
            }
        }
        session.setTotalScore(total);
        if (request != null && request.getReviewComment() != null) {
            session.setReviewComment(request.getReviewComment());
        }
        // 全部题处理完 → 已批阅（EXM-07）
        if (allGraded && !answers.isEmpty()) {
            session.setReviewStatus("DONE");
            session.setReviewedBy(operatorId);
            session.setReviewedAt(LocalDateTime.now());
        }
        examSessionMapper.updateById(session);

        ExamSession updated = examSessionMapper.selectById(sessionId);
        return buildSessionDTO(updated, true);
    }

    // ==================== 成绩查看 ====================

    @Override
    @Transactional(readOnly = true)
    public ExamSessionDTO myResult(Long sessionId, Long userId) {
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试会话不存在: " + sessionId);
        }
        if (userId != null && !userId.equals(session.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "只能查看本人成绩");
        }
        Exam exam = examMapper.selectById(session.getExamId());
        // EXA-09：已批阅 或 考试结束后可见
        boolean reviewDone = "DONE".equals(session.getReviewStatus());
        boolean examEnded = exam != null && LocalDateTime.now().isAfter(exam.getEndTime());
        if (!reviewDone && !examEnded) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "成绩尚未公布（待批阅）");
        }
        return buildSessionDTO(session, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamResultVO> resultsForExam(Long examId, Long operatorId) {
        Exam exam = examMapper.selectById(examId);
        if (exam == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试不存在: " + examId);
        }
        requireExamManageable(exam, operatorId);
        List<ExamQuestionRef> refs = listRefs(examId);
        Map<Long, ExamQuestionRef> refMap = new HashMap<>();
        for (ExamQuestionRef ref : refs) {
            refMap.put(ref.getId(), ref);
        }
        List<ExamSession> sessions = examSessionMapper.selectList(
                new QueryWrapper<ExamSession>().eq("exam_id", examId).orderByAsc("user_id"));

        // P1-2（越权修复）：非超管仅可见本人组织学生的成绩（fail-close）
        if (!isSuperAdmin()) {
            Long operatorOrgId = operatorId != null ? resolveUserOrgId(operatorId) : null;
            if (operatorOrgId == null) {
                return new ArrayList<>();
            }
            sessions = sessions.stream().filter(s -> {
                if (s.getUserId() == null) {
                    return false;
                }
                User u = userMapper.selectById(s.getUserId());
                return u != null && operatorOrgId.equals(u.getOrgId());
            }).toList();
        }

        List<ExamResultVO> result = new ArrayList<>();
        for (ExamSession session : sessions) {
            ExamResultVO vo = new ExamResultVO();
            vo.setSessionId(session.getId());
            vo.setUserId(session.getUserId());
            User user = userMapper.selectById(session.getUserId());
            if (user != null) {
                vo.setUsername(user.getUsername());
                vo.setRealName(user.getNickname());
                if (user.getOrgId() != null) {
                    Organization org = organizationMapper.selectById(user.getOrgId());
                    vo.setOrgName(org != null ? org.getName() : null);
                }
            }
            vo.setSessionStatus(session.getStatus());
            vo.setDurationSec(session.getDurationSec());
            vo.setTotalScore(session.getTotalScore());
            vo.setReviewStatus(session.getReviewStatus());

            List<ExamResultVO.AnswerScoreVO> answerVOs = new ArrayList<>();
            List<ExamAnswer> answers = examAnswerMapper.selectList(
                    new QueryWrapper<ExamAnswer>().eq("session_id", session.getId()));
            Map<Long, ExamAnswer> answerByRef = new HashMap<>();
            for (ExamAnswer answer : answers) {
                answerByRef.put(answer.getQuestionRefId(), answer);
            }
            for (ExamQuestionRef ref : refs) {
                ExamResultVO.AnswerScoreVO answerVO = new ExamResultVO.AnswerScoreVO();
                answerVO.setQuestionRefId(ref.getId());
                answerVO.setScore(ref.getScore());
                ExamAnswer answer = answerByRef.get(ref.getId());
                if (answer != null) {
                    answerVO.setAnswerId(answer.getId());
                    answerVO.setAutoScore(answer.getAutoScore());
                    answerVO.setManualScore(answer.getManualScore());
                    answerVO.setFinalScore(answer.getFinalScore());
                    answerVO.setQuestionType(answer.getQuestionType());
                    answerVO.setAnswerContent(answer.getAnswerContent());
                    answerVO.setAutoDetail(answer.getAutoDetail());
                    answerVO.setRecordId(answer.getRecordId());
                } else {
                    answerVO.setQuestionType(resolveQuestionType(ref));
                }
                // 回填题名（快照优先，缺库回退题库表）
                Map<String, Object> snapshot = parseSnapshot(ref.getSnapshot());
                answerVO.setQuestionName(snapshotStr(snapshot, "name"));
                if (answerVO.getQuestionName() == null) {
                    ExamQuestion q = examQuestionMapper.selectById(ref.getQuestionId());
                    answerVO.setQuestionName(q != null ? q.getName() : null);
                }
                answerVOs.add(answerVO);
            }
            vo.setAnswers(answerVOs);
            result.add(vo);
        }
        return result;
    }

    // ==================== 私有方法 ====================

    /** 是否超级管理员（角色 code=super-admin，与 StpInterfaceImpl 口径一致）。 */
    private boolean isSuperAdmin() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.hasRole("super-admin");
            }
        } catch (Exception ignored) {
            // 未登录/会话异常：按非超管处理（fail-close）
        }
        return false;
    }

    /** 查询指定用户的 org_id（用户不存在返回 null）。 */
    private Long resolveUserOrgId(Long userId) {
        if (userId == null) {
            return null;
        }
        User user = userMapper.selectById(userId);
        return user != null ? user.getOrgId() : null;
    }

    /**
     * P1-2 数据归属校验：非超管只能批阅本人组织学生的答卷（fail-close）。
     */
    private void checkSessionScope(ExamSession session, Long operatorId) {
        if (isSuperAdmin()) {
            return;
        }
        Long operatorOrgId = resolveUserOrgId(operatorId);
        Long ownerOrgId = resolveUserOrgId(session.getUserId());
        if (operatorOrgId == null || ownerOrgId == null || !operatorOrgId.equals(ownerOrgId)) {
            log.warn("跨组织批阅被拒绝：sessionId={}, ownerUserId={}, operator={}",
                    session.getId(), session.getUserId(), operatorId);
            throw new BusinessException(ApiCode.FORBIDDEN, "无权批阅其他组织学生的答卷");
        }
        Exam exam = examMapper.selectById(session.getExamId());
        if (exam == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "考试不存在，无法批阅");
        }
        requireExamManageable(exam, operatorId);
    }

    private void requireExamManageable(Exam exam, Long operatorId) {
        if (isSuperAdmin() || ExamStatus.PUBLISHED.getValue().equals(exam.getStatus())) {
            return;
        }
        if (operatorId == null || !operatorId.equals(exam.getCreatedBy())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "只能查看或批阅本人创建的未发布考试");
        }
    }

    /** 校验会话属于该用户且处于可作答状态（含超时兜底）。 */
    private ExamSession requireActiveSession(Long sessionId, Long userId) {
        ExamSession session = examSessionMapper.selectForUpdate(sessionId);
        if (session == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "考试会话不存在: " + sessionId);
        }
        if (userId != null && !userId.equals(session.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权操作他人答卷");
        }
        if (!SESSION_ENTERED.equals(session.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "答卷已提交，不能再修改作答");
        }
        if (session.getDeadline() != null
                && !LocalDateTime.now().isBefore(session.getDeadline())) {
            submit(sessionId, session.getUserId(), true);
            return null;
        }
        return session;
    }

    private ExamAnswer requireAnswer(Long sessionId, Long answerId) {
        ExamAnswer answer = examAnswerMapper.selectById(answerId);
        if (answer == null || !sessionId.equals(answer.getSessionId())) {
            throw new BusinessException(ApiCode.NOT_FOUND, "作答记录不存在: " + answerId);
        }
        return answer;
    }

    /** 保存作答后刷新 session 更新时间（仅触发 updated_at）。 */
    private void touchSession(ExamSession session) {
        session.setDurationSec(session.getDurationSec());
        examSessionMapper.updateById(session);
    }

    private List<ExamQuestionRef> listRefs(Long examId) {
        return examQuestionRefMapper.selectList(new QueryWrapper<ExamQuestionRef>()
                .eq("exam_id", examId).orderByAsc("sort_no"));
    }

    /** 解析题目类型：快照优先，回退题库表，默认 HANDS_ON。 */
    private String resolveQuestionType(ExamQuestionRef ref) {
        Map<String, Object> snapshot = parseSnapshot(ref.getSnapshot());
        String type = snapshotStr(snapshot, "questionType");
        if (type != null && !type.isBlank()) {
            return type;
        }
        ExamQuestion q = examQuestionMapper.selectById(ref.getQuestionId());
        return q != null && q.getQuestionType() != null ? q.getQuestionType() : TYPE_HANDS_ON;
    }

    /**
     * 客观题判分：比对 selectedKeys 与 correctKeys（全对得分，否则 0 分）。
     */
    private GradeResultDTO.ObjectiveGrade gradeObjective(ExamAnswer answer, ExamQuestionRef ref,
                                                         int maxScore) {
        GradeResultDTO.ObjectiveGrade og = new GradeResultDTO.ObjectiveGrade();
        ObjectiveContent content = loadObjectiveContent(ref);
        List<String> selectedKeys = parseSelectedKeys(answer.getAnswerContent());
        boolean correct = false;
        if (content != null && content.correctKeys != null && !content.correctKeys.isEmpty()) {
            Set<String> expected = new HashSet<>(content.correctKeys);
            Set<String> actual = new HashSet<>(selectedKeys);
            correct = expected.equals(actual);
        }
        og.setScore(correct ? maxScore : 0);
        og.setDetail(buildObjectiveDetailJson(correct, selectedKeys,
                content != null ? content.correctKeys : List.of()));
        return og;
    }

    private String buildObjectiveDetailJson(boolean correct, List<String> selectedKeys,
                                            List<String> correctKeys) {
        try {
            return OBJECT_MAPPER.writeValueAsString(Map.of(
                    "correct", correct,
                    "selectedKeys", selectedKeys,
                    "correctKeys", correctKeys));
        } catch (Exception e) {
            return "{}";
        }
    }

    private List<String> parseSelectedKeys(String answerContent) {
        if (answerContent == null || answerContent.isBlank()) {
            return List.of();
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(answerContent);
            JsonNode keys = node.get("selectedKeys");
            List<String> result = new ArrayList<>();
            if (keys != null && keys.isArray()) {
                keys.forEach(k -> result.add(k.asText()));
            }
            return result;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 加载客观题内容：快照优先，回退题库表。 */
    private ObjectiveContent loadObjectiveContent(ExamQuestionRef ref) {
        Map<String, Object> snapshot = parseSnapshot(ref.getSnapshot());
        String json = snapshot.get("objectiveContent") instanceof String s && !s.isBlank() ? s : null;
        if (json == null) {
            ExamQuestion q = examQuestionMapper.selectById(ref.getQuestionId());
            if (q != null && q.getObjectiveContent() != null && !q.getObjectiveContent().isBlank()) {
                json = q.getObjectiveContent();
            }
        }
        if (json == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(json, ObjectiveContent.class);
        } catch (Exception e) {
            log.warn("解析客观题内容失败，questionRefId={}", ref.getId(), e);
            return null;
        }
    }

    /** 客观题内容结构（判分依据，仅后端使用，绝不下发 correctKeys）。 */
    private static class ObjectiveContent {
        public String stem;
        public List<Option> options;
        public List<String> correctKeys;
        public String objectiveType;
    }

    private static class Option {
        public String key;
        public String text;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseSnapshot(String snapshotJson) {
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return Map.of();
        }
        try {
            return OBJECT_MAPPER.readValue(snapshotJson, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String snapshotStr(Map<String, Object> snapshot, String key) {
        Object v = snapshot.get(key);
        return v instanceof String s && !s.isBlank() ? s : null;
    }

    /**
     * 构建 ExamSessionDTO（含逐题明细）。
     *
     * <p>安全口径：客观题只回填 stem + options，绝不下发 correctKeys / referenceAnswer。
     */
    private ExamSessionDTO buildSessionDTO(ExamSession session, boolean includeAnswers) {
        ExamSessionDTO dto = new ExamSessionDTO();
        dto.setId(session.getId());
        dto.setExamId(session.getExamId());
        dto.setUserId(session.getUserId());
        dto.setEnterTime(session.getEnterTime());
        dto.setDeadline(session.getDeadline());
        dto.setSubmitTime(session.getSubmitTime());
        dto.setDurationSec(session.getDurationSec());
        dto.setStatus(session.getStatus());
        dto.setTotalScore(session.getTotalScore());
        dto.setReviewStatus(session.getReviewStatus());
        dto.setReviewComment(session.getReviewComment());

        Exam exam = examMapper.selectById(session.getExamId());
        if (exam != null) {
            dto.setExamName(exam.getName());
            dto.setExamTotalScore(exam.getTotalScore());
        }

        if (!includeAnswers) {
            return dto;
        }
        List<ExamQuestionRef> refs = listRefs(session.getExamId());
        Map<Long, ExamQuestionRef> refMap = new HashMap<>();
        for (ExamQuestionRef ref : refs) {
            refMap.put(ref.getId(), ref);
        }
        List<ExamAnswer> answers = examAnswerMapper.selectList(
                new QueryWrapper<ExamAnswer>().eq("session_id", session.getId()));
        // 按卷面顺序输出
        List<ExamAnswerDTO> answerDTOs = new ArrayList<>();
        for (ExamQuestionRef ref : refs) {
            for (ExamAnswer answer : answers) {
                if (!ref.getId().equals(answer.getQuestionRefId())) {
                    continue;
                }
                answerDTOs.add(buildAnswerDTO(answer, ref));
            }
        }
        dto.setAnswers(answerDTOs);
        return dto;
    }

    private ExamAnswerDTO buildAnswerDTO(ExamAnswer answer, ExamQuestionRef ref) {
        ExamAnswerDTO dto = new ExamAnswerDTO();
        dto.setId(answer.getId());
        dto.setSessionId(answer.getSessionId());
        dto.setQuestionRefId(answer.getQuestionRefId());
        dto.setQuestionId(ref.getQuestionId());
        dto.setScore(ref.getScore());
        dto.setQuestionType(answer.getQuestionType() != null
                ? answer.getQuestionType() : resolveQuestionType(ref));
        dto.setAnswerContent(answer.getAnswerContent());
        dto.setAutoScore(answer.getAutoScore());
        dto.setAutoDetail(answer.getAutoDetail());
        dto.setManualScore(answer.getManualScore());
        dto.setManualComment(answer.getManualComment());
        dto.setFinalScore(answer.getFinalScore());
        dto.setStatus(answer.getStatus());
        dto.setRecordId(answer.getRecordId());

        // 主机留痕回填
        if (answer.getAnsweredHosts() != null && !answer.getAnsweredHosts().isBlank()) {
            try {
                dto.setAnsweredHosts(OBJECT_MAPPER.readValue(answer.getAnsweredHosts(),
                        OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, Long.class)));
            } catch (Exception ignored) {
                // 留痕数据异常时置空
            }
        }

        // 回填题目名称/要求 + 客观题题干与选项（不含 correctKeys）
        Map<String, Object> snapshot = parseSnapshot(ref.getSnapshot());
        dto.setQuestionName(snapshotStr(snapshot, "name"));
        dto.setQuestionTitle(snapshotStr(snapshot, "title"));
        ExamQuestion question = examQuestionMapper.selectById(ref.getQuestionId());
        if (question != null) {
            if (dto.getQuestionName() == null) {
                dto.setQuestionName(question.getName());
            }
            if (dto.getQuestionTitle() == null) {
                dto.setQuestionTitle(question.getTitle());
            }
        }
        ObjectiveContent content = loadObjectiveContent(ref);
        if (content != null) {
            dto.setObjectiveStem(content.stem);
            if (content.options != null) {
                List<ExamAnswerDTO.ObjectiveOption> options = new ArrayList<>();
                for (Option o : content.options) {
                    ExamAnswerDTO.ObjectiveOption optionDTO = new ExamAnswerDTO.ObjectiveOption();
                    optionDTO.setKey(o.key);
                    optionDTO.setText(o.text);
                    options.add(optionDTO);
                }
                dto.setObjectiveOptions(options);
            }
        }
        return dto;
    }
}
