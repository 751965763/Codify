package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.ExamRecordConvertMapper;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.entity.Organization;
import io.github.kevin.codify.entity.ScoreAdjustLog;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.ScoreAdjustLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.ExamRecordService;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.dto.query.ExamRecordQuery;
import io.github.kevin.codify.web.dto.req.CodePracticeStartRequest;
import io.github.kevin.codify.web.dto.req.FinishPracticeRequest;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import io.github.kevin.codify.web.dto.req.PracticeCodeSubmitRequest;
import io.github.kevin.codify.web.dto.resp.ScoreAdjustLogDTO;
import io.github.kevin.codify.web.dto.req.ScoreAdjustRequest;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileContentDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.workspace.SnapshotService;
import io.github.kevin.codify.workspace.WorkspaceFileService;
import io.github.kevin.codify.workspace.WorkspaceService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 上机练习记录业务服务实现（MyBatis-Plus 版）。
 *
 * <p>未继承 {@link io.github.kevin.codify.service.base.AbstractCrudService}：
 * 其接口为 {@code startExam / page / getById}，无标准 create/update/delete，强套会留下无用的死方法。
 * 本类仅做实体 HasAudit 化与 toDTO 减样板（MapStruct 转换实体派生字段 + 关联 enrichment）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamRecordServiceImpl implements ExamRecordService {

    private final ExamRecordMapper examRecordMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final UserMapper userMapper;
    private final HostMapper hostMapper;
    private final PracticeService practiceService;
    private final ExamRecordConvertMapper examRecordConvertMapper;
    // V11 新增依赖
    private final ScoreAdjustLogMapper scoreAdjustLogMapper;
    private final ExamGradeServiceInternal examGradeService;
    private final OrganizationMapper organizationMapper;
    // V17 新增：代码练习接入编程工作台（工作区归属校验 + SUBMIT 快照）
    private final WorkspaceService workspaceService;
    private final SnapshotService snapshotService;
    private final WorkspaceFileService workspaceFileService;
    private final HostServiceInternal hostServiceInternal;

    @Override
    @Transactional
    public ExamRecordDTO startExam(Long questionId, Long hostId, Long userId,
                                   Long practiceSessionId) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        if (examQuestionMapper.selectById(questionId) == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + questionId);
        }
        hostServiceInternal.authorizeAccess(userId, hostId);

        // V16：复用未完成的练习记录（暂存后重新进入练习页不再新建记录，凭证保留）
        ExamRecord existing = examRecordMapper.selectLatestInProgress(
                userId, questionId, hostId, "IN_PROGRESS", 1);
        if (existing != null) {
            fillSubmitCredentials(existing);
            return toDTO(existing);
        }

        LocalDateTime now = LocalDateTime.now();
        // 若前端未传入 practiceSessionId，则自动创建/复用练习会话
        Long sessionId;
        if (practiceSessionId != null) {
            practiceService.validateSessionAccess(practiceSessionId, userId, hostId);
            sessionId = practiceSessionId;
        } else {
            sessionId = practiceService.findOrStartSession(userId, hostId);
        }

        ExamRecord record = new ExamRecord();
        record.setQuestionId(questionId);
        record.setHostId(hostId);
        record.setUserId(userId);
        record.setPracticeSessionId(sessionId);
        record.setStartTime(now);
        record.setStatus("IN_PROGRESS");
        // createdAt / updatedAt 由 AuditMetaObjectHandler 插入时自动填充
        examRecordMapper.insert(record);
        return toDTO(record);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ExamRecordDTO> page(Long userId, long current, long size) {
        boolean canListAll = StpUtil.hasPermission("exam:record:listAll");
        LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<>();
        if (!canListAll) {
            if (userId == null) {
                throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
            }
            wrapper.eq(ExamRecord::getUserId, userId);
        } else {
            // V17：全量视图（教师/管理员）排除学生已撤回的记录，本人视图仍可见以便继续修改
            wrapper.ne(ExamRecord::getStatus, "REVOKED");
        }
        wrapper.orderByDesc(ExamRecord::getId);
        long pageCurrent = Math.max(1, current);
        long pageSize = Math.min(100, Math.max(1, size));
        Page<ExamRecord> page = examRecordMapper.selectPage(
                new Page<>(pageCurrent, pageSize), wrapper);
        return PageResult.of(new Page<ExamRecordDTO>(page.getCurrent(), page.getSize(), page.getTotal())
                .setRecords(toDTOList(page.getRecords())));
    }

    @Override
    @Transactional(readOnly = true)
    public ExamRecordDTO getById(Long id) {
        ExamRecord record = examRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + id);
        }
        checkRecordScope(record);
        return toDTO(record);
    }

    private ExamRecordDTO toDTO(ExamRecord record) {
        ExamRecordDTO dto = examRecordConvertMapper.toDTO(record);

        // 关联查询：题目标题与名称
        if (record.getQuestionId() != null) {
            ExamQuestion q = examQuestionMapper.selectById(record.getQuestionId());
            if (q != null) {
                dto.setQuestionTitle(q.getTitle());
                dto.setQuestionName(q.getName());
            }
        }

        // 关联查询：用户名
        if (record.getUserId() != null) {
            User u = userMapper.selectById(record.getUserId());
            if (u != null) {
                dto.setUsername(u.getUsername());
            }
        }

        // 关联查询：主机名/IP
        if (record.getHostId() != null) {
            Host h = hostMapper.selectById(record.getHostId());
            if (h != null) {
                dto.setHostName(h.getName());
                dto.setHostIp(h.getIp());
            }
        }

        return dto;
    }

    private List<ExamRecordDTO> toDTOList(List<ExamRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = ids(records, ExamRecord::getUserId);
        Map<Long, User> users = userIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return toDTOList(records, users);
    }

    private List<ExamRecordDTO> toDTOList(List<ExamRecord> records, Map<Long, User> users) {
        List<Long> questionIds = ids(records, ExamRecord::getQuestionId);
        Map<Long, ExamQuestion> questions = questionIds.isEmpty() ? Map.of()
                : examQuestionMapper.selectBatchIds(questionIds).stream()
                        .collect(Collectors.toMap(ExamQuestion::getId, Function.identity()));
        List<Long> hostIds = ids(records, ExamRecord::getHostId);
        Map<Long, Host> hosts = hostIds.isEmpty() ? Map.of()
                : hostMapper.selectBatchIds(hostIds).stream()
                        .collect(Collectors.toMap(Host::getId, Function.identity()));
        return records.stream().map(record -> {
            ExamRecordDTO dto = examRecordConvertMapper.toDTO(record);
            Long questionId = record.getQuestionId();
            ExamQuestion question = questionId != null ? questions.get(questionId) : null;
            if (question != null) {
                dto.setQuestionTitle(question.getTitle());
                dto.setQuestionName(question.getName());
            }
            Long recordUserId = record.getUserId();
            User user = recordUserId != null ? users.get(recordUserId) : null;
            if (user != null) {
                dto.setUsername(user.getUsername());
            }
            Long hostId = record.getHostId();
            Host host = hostId != null ? hosts.get(hostId) : null;
            if (host != null) {
                dto.setHostName(host.getName());
                dto.setHostIp(host.getIp());
            }
            return dto;
        }).toList();
    }

    private List<ExamRecordDTO> toDTOEnrichedList(List<ExamRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = ids(records, ExamRecord::getUserId);
        Map<Long, User> users = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        List<Long> orgIds = users.values().stream().map(User::getOrgId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, Organization> organizations = orgIds.isEmpty() ? Map.of()
                : organizationMapper.selectBatchIds(orgIds).stream()
                        .collect(Collectors.toMap(Organization::getId, Function.identity()));
        Map<Long, Integer> scores = new HashMap<>();
        for (ExamRecord record : records) {
            scores.put(record.getId(), record.getManualScore() != null
                    ? record.getManualScore() : record.getScore());
        }
        return toDTOList(records, users).stream().map(dto -> {
            User user = dto.getUserId() != null ? users.get(dto.getUserId()) : null;
            if (user != null) {
                dto.setUserRealName(user.getNickname());
                Organization organization = user.getOrgId() != null
                        ? organizations.get(user.getOrgId()) : null;
                dto.setOrgName(organization != null ? organization.getName() : null);
            }
            dto.setDisplayScore(dto.getId() != null ? scores.get(dto.getId()) : null);
            return dto;
        }).toList();
    }

    private static List<Long> ids(List<ExamRecord> records,
                                 Function<ExamRecord, Long> field) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ExamRecord record : records) {
            if (field.apply(record) != null) {
                ids.add(field.apply(record));
            }
        }
        return List.copyOf(ids);
    }

    // ==================== V11 新增：教师端查询增强 + 改分 / 重跑 ====================

    @Override
    @Transactional(readOnly = true)
    public PageResult<ExamRecordDTO> searchTeacher(ExamRecordQuery query) {
        assertTeacherQueryAccess();
        ExamRecordQuery q = query != null ? query : new ExamRecordQuery();
        LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<>();

        // V17：教师端一律排除已撤回记录（学生撤回后仅自己可见）
        wrapper.ne(ExamRecord::getStatus, "REVOKED");

        // EXR-02：按题目下钻
        if (q.getQuestionId() != null) {
            wrapper.eq(ExamRecord::getQuestionId, q.getQuestionId());
        }

        // 数据范围：组织扁平单级，user.org_id 精确匹配。
        // P1-2（越权修复）：非超管一律以本人 org_id 强制收敛（显式传参仅允许与本人一致，
        // 否则覆盖为本人 org）；无组织且非超管 fail-close 返回空页；超管可显式传 orgId 查任意组织。
        Long effectiveOrgId;
        if (isSuperAdmin()) {
            effectiveOrgId = q.getOrgId();
        } else {
            effectiveOrgId = currentUserOrgId();
            if (effectiveOrgId == null) {
                log.warn("教师多维查询被拒绝（操作者无组织且非超管，fail-close）：operator={}",
                        currentUserIdSafe());
                return PageResult.of(new Page<ExamRecordDTO>(q.getCurrent(), q.getSize()).setRecords(List.of()));
            }
        }
        List<Long> userIds = resolveUserIds(effectiveOrgId, q.getUserKeyword());
        if (userIds != null) {
            if (userIds.isEmpty()) {
                return PageResult.of(new Page<ExamRecordDTO>(q.getCurrent(), q.getSize()).setRecords(List.of()));
            }
            wrapper.in(ExamRecord::getUserId, userIds);
        }

        wrapper.orderByDesc(ExamRecord::getId);
        long pageCurrent = Math.max(1, q.getCurrent());
        long pageSize = Math.min(100, Math.max(1, q.getSize()));
        Page<ExamRecord> page = examRecordMapper.selectPage(
                new Page<>(pageCurrent, pageSize), wrapper);
        return PageResult.of(new Page<ExamRecordDTO>(page.getCurrent(), page.getSize(), page.getTotal())
                .setRecords(toDTOEnrichedList(page.getRecords())));
    }

    @Override
    @Transactional(readOnly = true)
    public ExamRecordDTO detail(Long id) {
        ExamRecord record = examRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + id);
        }
        // V16：submit_screenshot / submit_output 为 select=false 大字段，显式补查供教师批阅与学生回填
        fillSubmitCredentials(record);
        // P1-2（越权修复）：非超管只能查看本人组织学生的记录
        checkRecordScope(record);
        // EXR-03：记录 + 主机名 + 用户/组织 + 会话时间 + score_detail（toDTO 已带评分明细）
        return toDTOEnriched(record);
    }

    @Override
    @Transactional
    public ExamRecordDTO adjustScore(Long recordId, ScoreAdjustRequest request, Long operatorId) {
        if (request == null || request.getNewScore() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "新分数不能为空");
        }
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        // P1-2（越权修复）：非超管只能改本人组织学生的分数
        checkRecordScope(record);

        // 分值上限校验（不越过题目满分）
        ExamQuestion question = examQuestionMapper.selectById(record.getQuestionId());
        if (question != null && question.getScore() != null
                && request.getNewScore() > question.getScore()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "新分数不能超过题目满分 " + question.getScore());
        }

        // 口径：old = 教师上次改分值（否则自动分）；manual_score 为最终分，score 保留自动原始值
        Integer oldScore = record.getManualScore() != null ? record.getManualScore() : record.getScore();
        record.setManualScore(request.getNewScore());
        record.setAdjustComment(request.getComment());
        record.setUpdatedAt(LocalDateTime.now());
        examRecordMapper.updateById(record);

        // EXR-05 改分留痕（append-only）
        ScoreAdjustLog logEntry = new ScoreAdjustLog();
        logEntry.setTargetType("EXAM_RECORD");
        logEntry.setTargetId(recordId);
        logEntry.setOldScore(oldScore);
        logEntry.setNewScore(request.getNewScore());
        logEntry.setComment(request.getComment());
        logEntry.setOperatorId(operatorId != null ? operatorId : 0L);
        logEntry.setCreatedAt(LocalDateTime.now());
        scoreAdjustLogMapper.insert(logEntry);
        log.info("练习记录改分：recordId={}, old={}, new={}, operator={}",
                recordId, oldScore, request.getNewScore(), operatorId);

        return toDTOEnriched(record);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScoreAdjustLogDTO> listAdjustLogs(Long recordId) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        // P1-2（越权修复）：修改历史同样按归属收窄
        checkRecordScope(record);
        List<ScoreAdjustLog> logs = scoreAdjustLogMapper.selectList(
                new LambdaQueryWrapper<ScoreAdjustLog>()
                        .eq(ScoreAdjustLog::getTargetType, "EXAM_RECORD")
                        .eq(ScoreAdjustLog::getTargetId, recordId)
                        .orderByDesc(ScoreAdjustLog::getId));
        List<ScoreAdjustLogDTO> result = new ArrayList<>();
        for (ScoreAdjustLog logEntry : logs) {
            ScoreAdjustLogDTO dto = new ScoreAdjustLogDTO();
            dto.setId(logEntry.getId());
            dto.setTargetType(logEntry.getTargetType());
            dto.setTargetId(logEntry.getTargetId());
            dto.setOldScore(logEntry.getOldScore());
            dto.setNewScore(logEntry.getNewScore());
            dto.setComment(logEntry.getComment());
            dto.setOperatorId(logEntry.getOperatorId());
            dto.setCreatedAt(logEntry.getCreatedAt());
            if (logEntry.getOperatorId() != null) {
                User operator = userMapper.selectById(logEntry.getOperatorId());
                if (operator != null) {
                    dto.setOperatorName(operator.getNickname() != null
                            ? operator.getNickname() : operator.getUsername());
                }
            }
            result.add(dto);
        }
        return result;
    }

    @Override
    @Transactional
    public GradeResultDTO regrade(Long recordId) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        // P1-2（越权修复）：非超管只能重跑本人组织学生的记录
        checkRecordScope(record);

        // 命令来源：practice_command 表（旧数据）；新客户端模式命令不落库 → 无可重放命令
        List<String> commands = examGradeService.loadActualCommandsForRecord(
                record.getPracticeSessionId(), record.getUserId(), record.getHostId());
        if (commands == null || commands.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "无可重放命令：该记录没有可用的命令来源（新客户端模式下命令不上传落库），请使用手动改分");
        }

        // 纯函数重跑（不校验状态），结果写建议分 ai_score，绝不覆盖 score/manual_score
        GradeResultDTO result = examGradeService.gradeInternal(
                record.getId(), record.getQuestionId(), commands);
        record.setAiScore(result.getScore());
        try {
            record.setAiScoreDetail(new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(java.util.Map.of(
                            "matched", result.getMatched(),
                            "total", result.getTotal(),
                            "rate", result.getRate(),
                            "details", result.getDetails() != null ? result.getDetails() : List.of())));
        } catch (Exception e) {
            record.setAiScoreDetail("{}");
        }
        record.setUpdatedAt(LocalDateTime.now());
        examRecordMapper.updateById(record);
        log.info("练习记录重跑自动评分：recordId={}, 建议分={}", recordId, result.getScore());
        return result;
    }

    // ==================== V11 私有辅助 ====================

    private void assertTeacherQueryAccess() {
        if (isSuperAdmin()) {
            return;
        }
        try {
            if (StpUtil.isLogin() && !StpUtil.hasRole("student")
                    && StpUtil.hasPermission("exam:record:list")) {
                return;
            }
        } catch (Exception ignored) {
            // 身份或权限解析失败时拒绝查询
        }
        log.warn("教师练习记录查询被拒绝：operator={}", currentUserIdSafe());
        throw new BusinessException(ApiCode.FORBIDDEN, "无权查询教师练习记录");
    }

    /** 当前登录用户 ID（未登录返回 null，仅用于日志）。 */
    private Long currentUserIdSafe() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        } catch (Exception e) {
            return null;
        }
    }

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

    /**
     * P1-2 数据归属校验：非超管只能读/写本人组织学生的记录（fail-close）。
     *
     * <p>超管豁免；操作者无组织、记录归属用户无组织或组织不一致时一律拒绝。
     * V17：学生已撤回（REVOKED）的记录对非本人、非超管不可见。
     */
    private void checkRecordScope(ExamRecord record) {
        if (isSuperAdmin()) {
            return;
        }
        if (record.getUserId() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "练习记录缺少归属信息，拒绝访问");
        }
        if (record.getUserId().equals(currentUserIdSafe())) {
            return;
        }
        if ("REVOKED".equals(record.getStatus())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "该练习记录已被学生撤回");
        }
        boolean canReview = StpUtil.hasPermission("exam:paper:review") || StpUtil.hasRole("teacher");
        if (!canReview) {
            log.warn("练习记录非本人访问被拒绝：recordId={}, operator={}", record.getId(), currentUserIdSafe());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问其他学生的练习记录");
        }
        User owner = userMapper.selectById(record.getUserId());
        Long operatorOrgId = currentUserOrgId();
        if (operatorOrgId == null || owner == null || owner.getOrgId() == null
                || !operatorOrgId.equals(owner.getOrgId())) {
            log.warn("练习记录跨组织访问被拒绝：recordId={}, recordUserId={}, operator={}",
                    record.getId(), record.getUserId(), currentUserIdSafe());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问其他组织学生的记录");
        }
    }

    /** 当前登录用户的 org_id（未登录/无组织返回 null，即不收敛数据范围）。 */
    private Long currentUserOrgId() {
        try {
            if (StpUtil.isLogin()) {
                User user = userMapper.selectById(StpUtil.getLoginIdAsLong());
                return user != null ? user.getOrgId() : null;
            }
        } catch (Exception ignored) {
            // 未登录场景
        }
        return null;
    }

    /**
     * 根据组织与关键字解析用户 ID 过滤集合。
     *
     * @return null = 无需过滤；空列表 = 无匹配用户（调用方直接返回空页）
     */
    private List<Long> resolveUserIds(Long orgId, String keyword) {
        boolean hasOrg = orgId != null;
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (!hasOrg && !hasKeyword) {
            return null;
        }
        return userMapper.selectIdsByOrgAndKeyword(
                hasOrg ? orgId : null, hasKeyword ? keyword : null, 5000);
    }

    /** 增强版 toDTO：补充昵称/组织名/展示分（COALESCE(manual_score, score)）。 */
    private ExamRecordDTO toDTOEnriched(ExamRecord record) {
        ExamRecordDTO dto = toDTO(record);
        if (record.getUserId() != null) {
            User u = userMapper.selectById(record.getUserId());
            if (u != null) {
                dto.setUserRealName(u.getNickname());
                if (u.getOrgId() != null) {
                    Organization org = organizationMapper.selectById(u.getOrgId());
                    dto.setOrgName(org != null ? org.getName() : null);
                }
            }
        }
        // 展示分 = COALESCE(manual_score, score)
        dto.setDisplayScore(record.getManualScore() != null ? record.getManualScore() : record.getScore());
        return dto;
    }

    // ==================== V12：终端会话记录（命令+输出） ====================

    /** transcript 单条上限（字符数），与前端截断阈值一致，超出拒绝写入。 */
    private static final int MAX_TRANSCRIPT_CHARS = 400_000;

    @Override
    @Transactional
    public void saveTranscript(Long recordId, Long userId, String transcript) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "作答凭证不存在: " + recordId);
        }
        // 仅记录本人可写入（防越权覆盖他人答卷记录）
        if (userId == null || record.getUserId() == null || !record.getUserId().equals(userId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权写入该记录的终端会话");
        }
        if (transcript != null && transcript.length() > MAX_TRANSCRIPT_CHARS) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "终端会话记录过大（超过 " + MAX_TRANSCRIPT_CHARS + " 字符），请缩减后重试");
        }
        record.setTranscript(transcript);
        record.setUpdatedAt(LocalDateTime.now());
        examRecordMapper.updateById(record);
    }

    @Override
    @Transactional(readOnly = true)
    public String getTranscript(Long recordId) {
        // transcript 字段 select=false，需显式查询；同时带出归属字段执行数据范围校验
        ExamRecord record = examRecordMapper.selectOne(
                new LambdaQueryWrapper<ExamRecord>()
                        .select(ExamRecord::getId, ExamRecord::getUserId, ExamRecord::getStatus,
                                ExamRecord::getTranscript)
                        .eq(ExamRecord::getId, recordId));
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        checkRecordScope(record);
        return record.getTranscript();
    }

    // ==================== V14：完成练习（学生端提交凭证并结束） ====================

    /** 完成练习截图最多 3 张。 */
    private static final int MAX_SCREENSHOTS = 3;
    /**
     * 完成练习命令行结果上限（字符数）。与 V12 transcript 口径对齐：
     * 前端 {@code extractTerminalTranscript} 截断阈值为 300_000，且截断时会额外加一行前缀，
     * 取 400_000 留足余量，避免学生自动填充的终端全文被服务端误拒。
     * 学生手动粘贴超长文本仍会被拒绝并提示缩减。
     */
    private static final int MAX_SUBMIT_OUTPUT_CHARS = 400_000;
    /**
     * 单个截图 URL 上限（字符数）。3 × 256 + 2 个逗号 = 770 < submit_screenshot 列宽 VARCHAR(1024)，
     * 保证极端情况下 CSV 也不会超出列宽；实际上传 URL 形如 /uploads/202611/xxx.png，仅几十字符。
     */
    private static final int MAX_SCREENSHOT_URL_CHARS = 256;
    /** submit_screenshot 列宽（字符数），CSV 总长兜底校验用。 */
    private static final int MAX_SCREENSHOT_CSV_CHARS = 1024;

    /**
     * 完成练习：提交截图/命令行结果凭证并结束记录（学生端，仅需登录）。
     *
     * <p>Controller 使用 exam:practice 权限；Service 同时做「登录用户本人」归属校验。
     */
    @Override
    @Transactional
    public ExamRecordDTO finishPractice(Long recordId, Long userId, FinishPracticeRequest request) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        // 归属校验：仅记录本人可完成（防越权替他人结束练习）
        if (userId == null || record.getUserId() == null || !record.getUserId().equals(userId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权完成该练习记录");
        }
        // 考试作答记录必须走交卷流程，不允许从这里结束（练习页创建的记录 exam_answer_id 为 null）
        if (record.getExamAnswerId() != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试作答请通过交卷流程结束");
        }
        // 已废弃记录不可再提交
        if ("ABANDONED".equals(record.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该练习记录已废弃，无法完成");
        }

        // ---- 凭证处理 ----
        FinishPracticeRequest req = request != null ? request : new FinishPracticeRequest();
        String screenshotCsv = normalizeScreenshots(req.getScreenshots());
        String output = normalizeOutput(req.getCommandOutput());

        // 两类凭证至少提交一类
        if (screenshotCsv.isEmpty() && output.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请至少提交一张截图或命令行结果");
        }

        LocalDateTime now = LocalDateTime.now();
        boolean firstFinish = record.getFinishTime() == null;
        String newStatus = record.getStatus();
        LocalDateTime finishTime = record.getFinishTime();
        LocalDateTime endTime = record.getEndTime();
        Integer durationSec = record.getDurationSec();

        if (firstFinish) {
            // 首次完成：补全完成时间/结束时间/时长，并按需推进状态
            finishTime = now;
            endTime = now;
            long secs = record.getStartTime() != null
                    ? Duration.between(record.getStartTime(), now).getSeconds() : 0L;
            // 钳制到 0..Integer.MAX_VALUE（startTime 为 null 时按 0 处理）
            durationSec = (int) Math.max(0L, Math.min(secs, Integer.MAX_VALUE));
            if ("IN_PROGRESS".equals(record.getStatus())) {
                newStatus = "SUBMITTED";
            }
        }
        // 已完成（SUBMITTED/GRADED）：保留原 status 与 finishTime，仅允许补充/覆盖凭证，
        // 避免把已评分记录打回未评分。

        // 落库：必须用一次 LambdaUpdateWrapper 显式 set，绝不能用 updateById(record)。
        // 原因：submit_screenshot / submit_output 是 select=false 字段，且 MyBatis-Plus 默认
        // NOT_NULL 更新策略下 set null 无法清空旧值；显式 .set(...) 可写入空串完成覆盖。
        // 首次完成全量 set；重复提交只 set 三个凭证字段 + updatedAt，保持原状态/完成时间不动。
        LambdaUpdateWrapper<ExamRecord> update = new LambdaUpdateWrapper<ExamRecord>()
                .eq(ExamRecord::getId, recordId)
                .set(ExamRecord::getSubmitScreenshot, screenshotCsv)
                .set(ExamRecord::getSubmitOutput, output)
                .set(ExamRecord::getFinishTime, finishTime)
                .set(ExamRecord::getUpdatedAt, now);
        if (firstFinish) {
            update.set(ExamRecord::getEndTime, endTime)
                  .set(ExamRecord::getDurationSec, durationSec)
                  .set(ExamRecord::getStatus, newStatus);
        }
        examRecordMapper.update(null, update);

        // 同步回内存对象，供返回 DTO 使用（examRecordConvertMapper 是 MapStruct，会自动映射 finishTime）
        record.setSubmitScreenshot(screenshotCsv);
        record.setSubmitOutput(output);
        record.setFinishTime(finishTime);
        if (firstFinish) {
            record.setEndTime(endTime);
            record.setDurationSec(durationSec);
            record.setStatus(newStatus);
        }
        record.setUpdatedAt(now);

        return toDTO(record);
    }

    /**
     * V16 抽取：截图列表规范化与校验（finishPractice / saveDraft 共用，口径一致）。
     *
     * <p>过滤 null/空白后最多 {@link #MAX_SCREENSHOTS} 张；单 URL 必须 {@code /uploads/} 开头、
     * 不含逗号（保证 CSV 可解析）且长度 ≤ {@link #MAX_SCREENSHOT_URL_CHARS}；
     * CSV 总长 ≤ {@link #MAX_SCREENSHOT_CSV_CHARS} 兜底列宽。
     * 无有效截图返回空串（不用 null：LambdaUpdateWrapper 显式 set 空串才能覆盖旧值）。
     */
    private String normalizeScreenshots(List<String> screenshots) {
        List<String> urls = new ArrayList<>();
        if (screenshots != null) {
            for (String s : screenshots) {
                if (s != null && !s.isBlank()) {
                    urls.add(s.trim());
                }
            }
        }
        if (urls.size() > MAX_SCREENSHOTS) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "截图最多 3 张");
        }
        for (String url : urls) {
            // 防外链注入；不含逗号以保证 String.join(",") 拼接后可解析
            if (!url.startsWith("/uploads/")) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "截图 URL 必须以 /uploads/ 开头");
            }
            if (url.contains(",")) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "截图 URL 不能包含逗号");
            }
            if (url.length() > MAX_SCREENSHOT_URL_CHARS) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "截图 URL 过长（超过 " + MAX_SCREENSHOT_URL_CHARS + " 字符）");
            }
        }
        String screenshotCsv = urls.isEmpty() ? "" : String.join(",", urls);
        // 兜底：CSV 总长不得超过列宽，避免未来放宽单 URL 限制后出现静默截断/写库失败
        if (screenshotCsv.length() > MAX_SCREENSHOT_CSV_CHARS) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "截图地址总长超出限制，请减少截图数量后重试");
        }
        return screenshotCsv;
    }

    /**
     * V16 抽取：命令行结果规范化与校验（finishPractice / saveDraft 共用，口径一致）。
     * trim 后非空才采用，超过 {@link #MAX_SUBMIT_OUTPUT_CHARS} 拒绝；空返回空串。
     */
    private String normalizeOutput(String commandOutput) {
        String output = "";
        if (commandOutput != null) {
            String trimmed = commandOutput.trim();
            if (!trimmed.isEmpty()) {
                if (trimmed.length() > MAX_SUBMIT_OUTPUT_CHARS) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "命令行结果过大（超过 " + MAX_SUBMIT_OUTPUT_CHARS + " 字符），请缩减后重试");
                }
                output = trimmed;
            }
        }
        return output;
    }

    // ==================== V16 新增：暂存练习（保存凭证不结束记录） ====================

    /**
     * V16 暂存练习：仅保存凭证（截图/命令行结果），不结束记录，学生可继续练习。
     *
     * <p>与 {@link #finishPractice} 的差异：
     * 凭证允许两者皆空（空 = 清空草稿）；仅 IN_PROGRESS 可暂存；
     * 只 set 凭证两字段 + updatedAt，绝不动 status/endTime/durationSec/finishTime。
     */
    @Override
    @Transactional
    public ExamRecordDTO saveDraft(Long recordId, Long userId, FinishPracticeRequest request) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        // 归属校验：仅记录本人可暂存（防越权覆盖他人草稿）
        if (userId == null || record.getUserId() == null || !record.getUserId().equals(userId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权操作该练习记录");
        }
        // 考试作答凭证不支持暂存（练习页创建的记录 exam_answer_id 为 null）
        if (record.getExamAnswerId() != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试作答凭证不支持暂存");
        }
        // 已提交/已废弃不可暂存
        if (!"IN_PROGRESS".equals(record.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "练习已提交，不能暂存");
        }

        // 凭证校验与 finishPractice 同口径，但允许两者皆空（空 = 清空草稿）
        FinishPracticeRequest req = request != null ? request : new FinishPracticeRequest();
        String screenshotCsv = normalizeScreenshots(req.getScreenshots());
        String output = normalizeOutput(req.getCommandOutput());

        LocalDateTime now = LocalDateTime.now();
        // 落库：LambdaUpdateWrapper 显式 set（select=false 字段 + 空串覆盖旧值需要显式 set），
        // 只动凭证与 updatedAt，保持 status/endTime/durationSec/finishTime 不变。
        LambdaUpdateWrapper<ExamRecord> update = new LambdaUpdateWrapper<ExamRecord>()
                .eq(ExamRecord::getId, recordId)
                .set(ExamRecord::getSubmitScreenshot, screenshotCsv)
                .set(ExamRecord::getSubmitOutput, output)
                .set(ExamRecord::getUpdatedAt, now);
        examRecordMapper.update(null, update);

        record.setSubmitScreenshot(screenshotCsv);
        record.setSubmitOutput(output);
        record.setUpdatedAt(now);

        return toDTO(record);
    }

    /**
     * V16 抽取：显式补查 select=false 的 submit_screenshot / submit_output 大字段并 set 进实体。
     * 供 {@code detail}（教师批阅/学生回填）与 {@code startExam} 复用暂存记录时使用。
     */
    private void fillSubmitCredentials(ExamRecord record) {
        ExamRecord large = examRecordMapper.selectOne(
                new LambdaQueryWrapper<ExamRecord>()
                        .select(ExamRecord::getId, ExamRecord::getSubmitScreenshot,
                                ExamRecord::getSubmitOutput)
                        .eq(ExamRecord::getId, record.getId()));
        if (large != null) {
            record.setSubmitScreenshot(large.getSubmitScreenshot());
            record.setSubmitOutput(large.getSubmitOutput());
        }
    }

    // ==================== V17：代码练习（编程工作台）+ 撤回 / 删除 / 提交回看 ====================

    /** 代码练习可复用的未结束状态：进行中与已撤回（撤回后可继续修改并重新提交）。 */
    private static final List<String> CODE_PRACTICE_OPEN_STATUS = List.of("IN_PROGRESS", "REVOKED");

    /** 快照标签列宽（code_snapshot.label VARCHAR(128)），超出截断避免写库失败。 */
    private static final int MAX_SNAPSHOT_LABEL_CHARS = 128;

    @Override
    @Transactional
    public ExamRecordDTO startCodePractice(CodePracticeStartRequest request, Long userId) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        if (request == null || request.getQuestionId() == null || request.getCourseId() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "题目与课程不能为空");
        }
        ExamQuestion question = examQuestionMapper.selectById(request.getQuestionId());
        if (question == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + request.getQuestionId());
        }
        if (!Boolean.TRUE.equals(question.getIsOnline())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "题目未上线，无法进入代码练习");
        }
        // 工作区按 (用户, 课程) 唯一：先校验课程数据范围（学生已选课/教师任课/超管），再取或建
        workspaceService.assertCourseAccess(request.getCourseId(), userId);
        WorkspaceService.WorkspaceRef workspace = workspaceService.getOrCreateRef(userId, request.getCourseId());

        // 暂存或撤回后重新进入：复用同一条记录，代码在工作区里继续编辑
        ExamRecord existing = examRecordMapper.selectLatestOpenCodePractice(
                userId, request.getQuestionId(), workspace.id(), CODE_PRACTICE_OPEN_STATUS, 1);
        if (existing != null) {
            fillSubmitCredentials(existing);
            return toDTO(existing);
        }

        ExamRecord record = new ExamRecord();
        record.setQuestionId(request.getQuestionId());
        record.setUserId(userId);
        record.setWorkspaceId(workspace.id());
        record.setStartTime(LocalDateTime.now());
        record.setStatus("IN_PROGRESS");
        examRecordMapper.insert(record);
        log.info("代码练习开始：record={}, user={}, question={}, workspace={}",
                record.getId(), userId, request.getQuestionId(), workspace.id());
        return toDTO(record);
    }

    @Override
    @Transactional
    public ExamRecordDTO submitCodePractice(Long recordId, Long userId,
                                            PracticeCodeSubmitRequest request) {
        ExamRecord record = requireOwnPractice(recordId, userId, "提交");
        if (record.getWorkspaceId() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该记录不是代码练习，请从终端练习页交卷");
        }
        if (!CODE_PRACTICE_OPEN_STATUS.contains(record.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "练习已提交，如需修改请先撤回");
        }

        workspaceService.getOwnedRef(record.getWorkspaceId(), userId);
        SnapshotDTO snapshot;
        try {
            snapshot = snapshotService.create(
                    record.getWorkspaceId(), CodeSnapshot.TYPE_SUBMIT, submitLabel(request, record)).snapshot();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("代码练习快照失败：record={} reason={}", recordId, e.toString());
            throw new BusinessException(ApiCode.INTERNAL, "代码提交失败：" + e.getMessage());
        }

        LocalDateTime now = LocalDateTime.now();
        Integer durationSec = record.getStartTime() != null
                ? (int) Math.max(0L, Math.min(
                        Duration.between(record.getStartTime(), now).getSeconds(), Integer.MAX_VALUE))
                : record.getDurationSec();
        // 显式 set：revoke_time 需清空为 NULL，updateById 的 NOT_NULL 策略写不进 null
        examRecordMapper.update(null, new LambdaUpdateWrapper<ExamRecord>()
                .eq(ExamRecord::getId, recordId)
                .set(ExamRecord::getSnapshotId, snapshot.id())
                .set(ExamRecord::getStatus, "SUBMITTED")
                .set(ExamRecord::getFinishTime, now)
                .set(ExamRecord::getEndTime, now)
                .set(ExamRecord::getDurationSec, durationSec)
                .set(ExamRecord::getRevokeTime, null)
                .set(ExamRecord::getUpdatedAt, now));

        record.setSnapshotId(snapshot.id());
        record.setStatus("SUBMITTED");
        record.setFinishTime(now);
        record.setEndTime(now);
        record.setDurationSec(durationSec);
        record.setRevokeTime(null);
        record.setUpdatedAt(now);
        log.info("代码练习提交：record={}, snapshot={}, commit={}, user={}",
                recordId, snapshot.id(), snapshot.gitCommit(), userId);
        return toDTO(record);
    }

    @Override
    @Transactional
    public ExamRecordDTO revokePractice(Long recordId, Long userId) {
        ExamRecord record = requireOwnPractice(recordId, userId, "撤回");
        String originStatus = record.getStatus();
        if (!"SUBMITTED".equals(originStatus) && !"GRADED".equals(originStatus)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅已提交或已批阅的练习可以撤回");
        }
        LocalDateTime now = LocalDateTime.now();
        examRecordMapper.update(null, new LambdaUpdateWrapper<ExamRecord>()
                .eq(ExamRecord::getId, recordId)
                .set(ExamRecord::getStatus, "REVOKED")
                .set(ExamRecord::getRevokeTime, now)
                .set(ExamRecord::getUpdatedAt, now));
        record.setStatus("REVOKED");
        record.setRevokeTime(now);
        record.setUpdatedAt(now);
        // 得分与快照保留：重新提交后覆盖 snapshot_id，历史仍留在 code_snapshot
        log.info("练习记录撤回：record={}, user={}, 原状态={}", recordId, userId, originStatus);
        return toDTO(record);
    }

    @Override
    @Transactional
    public void deletePractice(Long recordId, Long userId) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        boolean owner = userId != null && userId.equals(record.getUserId());
        if (!owner && !isSuperAdmin()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权删除该练习记录");
        }
        if (record.getExamAnswerId() != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试作答记录请通过考试流程处理");
        }
        // 工作区与快照不删：代码历史属于课程工作区，删除的只是这条练习凭证
        examRecordMapper.deleteById(recordId);
        log.info("练习记录删除：record={}, operator={}, 归属用户={}",
                recordId, userId, record.getUserId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SnapshotFileDTO> listPracticeCodeFiles(Long recordId) {
        ExamRecord record = loadReplayRecord(recordId);
        if (record.getSnapshotId() == null) {
            // 未提交：兜底展示练习工作区当前代码，教师批阅未提交记录也能看到代码
            return listCurrentWorkspaceFiles(record);
        }
        try {
            return snapshotService.listFilesAt(record.getSnapshotId()).stream()
                    .map(file -> new SnapshotFileDTO(file.path(), file.size()))
                    .toList();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取提交文件清单失败：" + e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public SnapshotFileContentDTO readPracticeCodeFile(Long recordId, String path) {
        ExamRecord record = loadReplayRecord(recordId);
        if (path == null || path.isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径不能为空");
        }
        if (record.getSnapshotId() == null) {
            // 未提交：兜底读取练习工作区当前文件
            if (record.getWorkspaceId() == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "该练习记录没有提交的代码");
            }
            return new SnapshotFileContentDTO(path,
                    workspaceFileService.readOfWorkspace(record.getWorkspaceId(), path).content());
        }
        try {
            return new SnapshotFileContentDTO(path,
                    snapshotService.readFileAt(record.getSnapshotId(), path));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取提交文件失败：" + e.getMessage());
        }
    }

    /** 未提交快照时，列出练习工作区当前文件（扁平化文件树；工作区不可读时返回空）。 */
    private List<SnapshotFileDTO> listCurrentWorkspaceFiles(ExamRecord record) {
        if (record.getWorkspaceId() == null) {
            return List.of();
        }
        try {
            List<SnapshotFileDTO> files = new ArrayList<>();
            collectWorkspaceFiles(
                    workspaceFileService.treeOfWorkspace(record.getWorkspaceId()), files);
            return files;
        } catch (BusinessException e) {
            log.warn("练习工作区文件树读取失败：record={}, workspace={}, err={}",
                    record.getId(), record.getWorkspaceId(), e.getMessage());
            return List.of();
        }
    }

    private void collectWorkspaceFiles(WorkspaceFileService.TreeNode node,
                                       List<SnapshotFileDTO> out) {
        if (node == null) {
            return;
        }
        if (!node.dir()) {
            if (node.path() != null && !node.path().isEmpty()) {
                out.add(new SnapshotFileDTO(node.path(), node.size()));
            }
            return;
        }
        if (node.children() == null) {
            return;
        }
        for (WorkspaceFileService.TreeNode child : node.children()) {
            collectWorkspaceFiles(child, out);
        }
    }

    /** 本人 + 练习凭证（非考试作答）校验：提交 / 撤回共用。 */
    private ExamRecord requireOwnPractice(Long recordId, Long userId, String action) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        if (!userId.equals(record.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权" + action + "该练习记录");
        }
        if (record.getExamAnswerId() != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "考试作答请通过考试流程处理");
        }
        return record;
    }

    /** 回看数据范围：本人/超管放行，已撤回记录拒绝他人，其余按教师组织收敛。 */
    private ExamRecord loadReplayRecord(Long recordId) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + recordId);
        }
        checkRecordScope(record);
        return record;
    }

    /** 提交快照标签：请求为空时按题目标识生成，并截断到列宽内。 */
    private String submitLabel(PracticeCodeSubmitRequest request, ExamRecord record) {
        String label = request != null && request.getLabel() != null
                ? request.getLabel().trim() : "";
        if (label.isEmpty()) {
            ExamQuestion question = record.getQuestionId() != null
                    ? examQuestionMapper.selectById(record.getQuestionId()) : null;
            String name = question == null ? ""
                    : (question.getName() != null && !question.getName().isBlank()
                            ? question.getName() : question.getTitle());
            label = name == null || name.isBlank() ? "练习提交 #" + record.getId() : "练习提交：" + name;
        }
        return label.length() > MAX_SNAPSHOT_LABEL_CHARS
                ? label.substring(0, MAX_SNAPSHOT_LABEL_CHARS) : label;
    }
}
