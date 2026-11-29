package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.converter.HostConvertMapper;
import io.github.kevin.codify.entity.ExamHost;
import io.github.kevin.codify.entity.ExamSession;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.mapper.ExamHostMapper;
import io.github.kevin.codify.mapper.ExamSessionMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamAccessServiceImpl implements ExamAccessService {

    private static final String ENTERED = "ENTERED";
    private static final String EXAM_MANAGE_PERMISSION = "exam:paper:manage";

    private final ExamSessionMapper examSessionMapper;
    private final ExamHostMapper examHostMapper;
    private final HostMapper hostMapper;
    private final HostConvertMapper hostConvertMapper;

    @Override
    @Transactional(readOnly = true)
    public boolean isHostAllowedForUser(Long userId, Long hostId) {
        try {
            if (userId == null || hostId == null) {
                return false;
            }
            List<ExamSession> activeSessions = activeSessions(userId);
            if (activeSessions.isEmpty()) {
                return true;
            }
            Map<Long, List<Long>> allowedByExam = allowedHostsByExam(activeSessions);
            for (ExamSession session : activeSessions) {
                List<Long> allowed = allowedByExam.getOrDefault(session.getExamId(), List.of());
                if (!allowed.isEmpty() && !allowed.contains(hostId)) {
                    log.warn("考试主机管控拒绝握手：userId={}, hostId={}, examId={}（hostId 不在 exam_host 集合内）",
                            userId, hostId, session.getExamId());
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            log.warn("考试主机管控校验异常，fail-close 拒绝：userId={}, hostId={}, err={}",
                    userId, hostId, e.getMessage());
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isHostSharedForUser(Long userId, Long hostId) {
        try {
            if (userId == null || hostId == null) {
                return false;
            }
            List<ExamSession> activeSessions = activeSessions(userId);
            if (activeSessions.isEmpty()) {
                return false;
            }
            return allowedHostsByExam(activeSessions).values().stream()
                    .anyMatch(hostIds -> hostIds.contains(hostId));
        } catch (Exception e) {
            log.warn("考试共享主机校验异常，fail-close 拒绝：userId={}, hostId={}, err={}",
                    userId, hostId, e.getMessage());
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveExam(Long userId) {
        if (userId == null) {
            return true;
        }
        try {
            return !activeSessions(userId).isEmpty();
        } catch (Exception e) {
            log.warn("进行中考试查询异常，按存在考试拒绝 ad-hoc：userId={}, err={}", userId, e.getMessage());
            return true;
        }
    }

    private List<ExamSession> activeSessions(Long userId) {
        return examSessionMapper.selectActiveListByUser(userId, ENTERED, LocalDateTime.now());
    }

    private Map<Long, List<Long>> allowedHostsByExam(List<ExamSession> sessions) {
        List<Long> examIds = sessions.stream().map(ExamSession::getExamId)
                .filter(Objects::nonNull).distinct().toList();
        if (examIds.isEmpty()) {
            return Map.of();
        }
        return examHostMapper.selectList(new QueryWrapper<ExamHost>().in("exam_id", examIds)).stream()
                .collect(Collectors.groupingBy(ExamHost::getExamId,
                        Collectors.mapping(ExamHost::getHostId, Collectors.toList())));
    }

    private List<Host> listExamHosts(Long examId) {
        if (examId == null) {
            return Collections.emptyList();
        }
        List<ExamHost> links = examHostMapper.selectList(
                new QueryWrapper<ExamHost>().eq("exam_id", examId));
        if (links.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> hostIds = links.stream().map(ExamHost::getHostId).toList();
        return hostMapper.selectBatchIds(hostIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostDTO> listExamHostDTOs(Long examId) {
        try {
            Long userId = currentUserId();
            if (userId == null) {
                return List.of();
            }
            if (!canManageExams() && activeSessions(userId).stream()
                    .noneMatch(session -> examId != null && examId.equals(session.getExamId()))) {
                return List.of();
            }
            return listExamHosts(examId).stream().map(hostConvertMapper::toDTO).toList();
        } catch (Exception e) {
            log.warn("考试主机列表查询失败，fail-close 返回空列表：examId={}, err={}", examId, e.getMessage());
            return List.of();
        }
    }

    private Long currentUserId() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean canManageExams() {
        try {
            return StpUtil.isLogin() && StpUtil.hasPermission(EXAM_MANAGE_PERMISSION);
        } catch (Exception e) {
            return false;
        }
    }
}
