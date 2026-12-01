package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.mapper.ExamStatisticsMapper;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.DetailRow;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.GroupRow;
import io.github.kevin.codify.service.ExamStatisticsService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.vo.ExamStatisticsVO;
import io.github.kevin.codify.web.vo.StatItemVO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamStatisticsServiceImpl implements ExamStatisticsService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Map<String, String> STATUS_NAMES = new LinkedHashMap<>();

    static {
        STATUS_NAMES.put("IN_PROGRESS", "进行中");
        STATUS_NAMES.put("SUBMITTED", "已提交");
        STATUS_NAMES.put("GRADED", "已批阅");
        STATUS_NAMES.put("ABANDONED", "已放弃");
        STATUS_NAMES.put("UNKNOWN", "未知");
    }

    private final ExamStatisticsMapper examStatisticsMapper;
    private final UserService userService;

    @Override
    @Transactional(readOnly = true)
    public ExamStatisticsVO stats() {
        ExamStatisticsVO vo = new ExamStatisticsVO();
        DataScope scope = resolveScope();
        if (scope.kind() == ScopeKind.NONE) {
            vo.setTotalSessions(0L);
            vo.setByOrg(List.of());
            vo.setByChapter(List.of());
            vo.setByStatus(List.of());
            return vo;
        }

        String kind = scope.kind().name();
        vo.setByOrg(toStatItems(examStatisticsMapper.groupByOrg(kind, scope.orgId(), scope.userId())));
        vo.setByChapter(toStatItems(examStatisticsMapper.groupByChapter(kind, scope.orgId(), scope.userId())));
        vo.setByStatus(toStatItems(examStatisticsMapper.groupByStatus(kind, scope.orgId(), scope.userId())));
        vo.setTotalSessions(examStatisticsMapper.countTotal(kind, scope.orgId(), scope.userId()));
        return vo;
    }

    private static List<StatItemVO> toStatItems(List<GroupRow> rows) {
        return rows.stream().map(row -> {
            StatItemVO item = new StatItemVO();
            item.setId(row.getId() == null ? "UNKNOWN" : row.getId());
            item.setName(row.getName() == null ? "" : row.getName());
            item.setCount(row.getCnt() == null ? 0L : row.getCnt());
            return item;
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ExamRecordDTO> detail(String dimension, String id, long current, long size) {
        if (dimension == null || dimension.isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "统计维度不能为空");
        }
        String dim = dimension.trim().toLowerCase(Locale.ROOT);
        if (!dim.equals("org") && !dim.equals("chapter") && !dim.equals("status")) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "不支持的统计维度: " + dimension);
        }

        DataScope scope = resolveScope();
        long pageCurrent = Math.max(1, current);
        long pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        if (scope.kind() == ScopeKind.NONE) {
            return emptyPage(pageCurrent, pageSize);
        }

        Long groupId = null;
        String status = null;
        boolean nullStatus = false;
        if (dim.equals("org") || dim.equals("chapter")) {
            groupId = parseNumericId(id, dim.equals("org") ? "组织" : "章节");
        } else {
            status = normalizeStatus(id);
            if (status == null) {
                return emptyPage(pageCurrent, pageSize);
            }
            nullStatus = "UNKNOWN".equals(status);
            if (nullStatus) {
                status = null;
            }
        }

        Page<DetailRow> page = examStatisticsMapper.selectDetail(
                new Page<>(pageCurrent, pageSize), scope.kind().name(), scope.orgId(), scope.userId(),
                dim, groupId, status, nullStatus);
        Page<ExamRecordDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(ExamStatisticsServiceImpl::toDTO).toList());
        return PageResult.of(result);
    }

    private static ExamRecordDTO toDTO(DetailRow row) {
        ExamRecordDTO dto = new ExamRecordDTO();
        dto.setId(row.getId());
        dto.setQuestionId(row.getQuestionId());
        dto.setQuestionTitle(row.getQuestionTitle());
        dto.setQuestionName(row.getQuestionName());
        dto.setUserId(row.getUserId());
        dto.setUsername(row.getUsername());
        dto.setUserRealName(row.getUserRealName());
        dto.setOrgName(row.getOrgName());
        dto.setHostId(row.getHostId());
        dto.setHostName(row.getHostName());
        dto.setHostIp(row.getHostIp());
        dto.setPracticeSessionId(row.getPracticeSessionId());
        dto.setWorkspaceId(row.getWorkspaceId());
        dto.setSnapshotId(row.getSnapshotId());
        dto.setRevokeTime(row.getRevokeTime());
        dto.setStartTime(row.getStartTime());
        dto.setEndTime(row.getEndTime());
        dto.setFinishTime(row.getFinishTime());
        dto.setSubmitScreenshot(row.getSubmitScreenshot());
        dto.setSubmitOutput(row.getSubmitOutput());
        dto.setDurationSec(row.getDurationSec());
        dto.setScore(row.getScore());
        dto.setManualScore(row.getManualScore());
        dto.setAdjustComment(row.getAdjustComment());
        dto.setExamAnswerId(row.getExamAnswerId());
        dto.setDisplayScore(row.getDisplayScore());
        dto.setScoreDetail(row.getScoreDetail());
        dto.setStatus(row.getStatus());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private static <T> PageResult<T> emptyPage(long current, long size) {
        return new PageResult<>(List.of(), 0L, current, size, 0L);
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        for (Map.Entry<String, String> entry : STATUS_NAMES.entrySet()) {
            if (entry.getValue().equals(value)) {
                return entry.getKey();
            }
        }
        for (String key : STATUS_NAMES.keySet()) {
            if (key.equalsIgnoreCase(value)) {
                return key;
            }
        }
        return null;
    }

    private static Long parseNumericId(String id, String label) {
        if (id == null || id.isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, label + "分组 ID 不能为空");
        }
        try {
            long value = Long.parseLong(id.trim());
            if (value < 0) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, label + "分组 ID 非法: " + id);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, label + "分组 ID 非法: " + id);
        }
    }

    private enum ScopeKind { ALL, ORG, USER, NONE }

    private record DataScope(ScopeKind kind, Long orgId, Long userId) {
        static DataScope all() {
            return new DataScope(ScopeKind.ALL, null, null);
        }

        static DataScope org(Long orgId) {
            return new DataScope(ScopeKind.ORG, orgId, null);
        }

        static DataScope user(Long userId) {
            return new DataScope(ScopeKind.USER, null, userId);
        }

        static DataScope none() {
            return new DataScope(ScopeKind.NONE, null, null);
        }
    }

    private DataScope resolveScope() {
        try {
            if (!StpUtil.isLogin()) {
                return DataScope.none();
            }
            long loginId = StpUtil.getLoginIdAsLong();
            if (StpUtil.hasRole("super-admin")) {
                return DataScope.all();
            }
            if (StpUtil.hasRole("student")) {
                return DataScope.user(loginId);
            }
            UserDTO operator = userService.getUserDTOById(loginId);
            Long orgId = operator == null ? null : operator.getOrgId();
            if (orgId == null) {
                log.warn("上机统计被拒绝（教师无组织，fail-close）：operator={}", loginId);
                return DataScope.none();
            }
            return DataScope.org(orgId);
        } catch (Exception e) {
            log.warn("上机统计数据范围解析失败（fail-close）：{}", e.getMessage());
            return DataScope.none();
        }
    }
}
