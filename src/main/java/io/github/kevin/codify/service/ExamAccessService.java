package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.resp.HostDTO;
import java.util.List;

/**
 * 考试主机访问控制服务接口（供 SSH WS 握手拦截器调用）。
 *
 * <p>规则（主理人已拍板 fail-close）：若该用户存在"进行中"的考试会话
 * （exam_session.status=ENTERED 且未交卷、在时间窗口内），则 hostId 必须
 * 属于该场考试的 exam_host 集合，否则拒绝；exam_host 为空 = 学生自选主机 + 留痕；
 * 无进行中考试会话 → 放行（练习照旧）。
 */
public interface ExamAccessService {

    /**
     * 判断用户当前是否允许连接指定主机。
     *
     * <p>实现须 fail-close：任何内部异常一律返回 false（仅影响确有进行中考试的用户场景，
     * 由拦截器统一 log.warn）。
     *
     * @param userId 用户 ID
     * @param hostId 目标主机 ID
     * @return true = 允许连接
     */
    boolean isHostAllowedForUser(Long userId, Long hostId);

    /** 仅当主机被明确列入用户当前进行中考试的 exam_host 时返回 true。 */
    boolean isHostSharedForUser(Long userId, Long hostId);

    /** 用户存在进行中考试时返回 true；校验异常时按 true 拒绝 ad-hoc 连接。 */
    boolean hasActiveExam(Long userId);

    /** 查询某场考试的可用主机列表，凭据由转换器移除；学生仅能查询本人已进入且进行中的考试。 */
    List<HostDTO> listExamHostDTOs(Long examId);
}
