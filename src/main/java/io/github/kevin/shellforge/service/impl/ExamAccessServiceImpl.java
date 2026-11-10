package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.shellforge.entity.ExamHost;
import io.github.kevin.shellforge.entity.ExamSession;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.mapper.ExamHostMapper;
import io.github.kevin.shellforge.mapper.ExamSessionMapper;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.service.ExamAccessService;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 考试主机访问控制服务实现。
 *
 * <p>规则（主理人已拍板 fail-close）：
 * <ol>
 *   <li>用户无"进行中"考试会话（status=ENTERED 且未过 deadline）→ 放行（练习照旧）；</li>
 *   <li>有进行中会话：该场考试 exam_host 集合为空 → 放行（学生自选主机 + answered_hosts 留痕）；</li>
 *   <li>有进行中会话且 exam_host 非空 → hostId 必须在集合内，否则拒绝；</li>
 *   <li>内部任何异常 → 返回 false（fail-close），由拦截器 log.warn。</li>
 * </ol>
 *
 * <p>查询均走索引（uk_es + idx_es_status + uk_exam_host），握手关键路径开销可忽略。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamAccessServiceImpl implements ExamAccessService {

    private final ExamSessionMapper examSessionMapper;
    private final ExamHostMapper examHostMapper;
    private final HostMapper hostMapper;

    @Override
    @Transactional(readOnly = true)
    public boolean isHostAllowedForUser(Long userId, Long hostId) {
        try {
            if (userId == null || hostId == null) {
                return false;
            }
            // 1. 是否存在进行中的考试会话（ENTERED 且未过 deadline）
            ExamSession active = examSessionMapper.selectOne(
                    new QueryWrapper<ExamSession>()
                            .eq("user_id", userId)
                            .eq("status", "ENTERED")
                            .gt("deadline", LocalDateTime.now())
                            .orderByDesc("id")
                            .last("LIMIT 1"));
            if (active == null) {
                // 无进行中考试 → 练习场景照旧放行
                return true;
            }

            // 2. 有进行中考试：exam_host 为空 = 学生自选主机（留痕），放行
            List<ExamHost> allowed = examHostMapper.selectList(
                    new QueryWrapper<ExamHost>().eq("exam_id", active.getExamId()));
            if (allowed.isEmpty()) {
                return true;
            }

            // 3. hostId 必须在该场考试的 exam_host 集合内
            boolean inScope = allowed.stream().anyMatch(eh -> hostId.equals(eh.getHostId()));
            if (!inScope) {
                log.warn("考试主机管控拒绝握手：userId={}, hostId={}, examId={}（hostId 不在 exam_host 集合内）",
                        userId, hostId, active.getExamId());
            }
            return inScope;
        } catch (Exception e) {
            // fail-close：异常一律拒绝（仅影响确有进行中考试/查询异常场景）
            log.warn("考试主机管控校验异常，fail-close 拒绝：userId={}, hostId={}, err={}",
                    userId, hostId, e.getMessage());
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Host> listExamHosts(Long examId) {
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
}
