package io.github.kevin.codify.service;

import io.github.kevin.codify.web.vo.RankRecordVO;
import io.github.kevin.codify.web.vo.RankVO;
import java.util.List;

/**
 * SSH 练习会话与评分业务服务。
 *
 * <p>会话生命周期：{@link #startSession} 标记 ONGOING → {@link #recordCommand} 记录每条命令
 * → {@link #finishSession} 汇总命令数与时长并落库评分（status=SCORED）。
 */
public interface PracticeService {

    /** 开始一次练习会话，返回会话 id。 */
    Long startSession(Long userId, Long hostId);

    /**
     * 查找或创建练习会话（幂等）。
     *
     * <p>若该用户+主机已存在 ONGOING 状态的会话则直接返回其 id，
     * 否则新建。用于 ExamRecord 和 SSH WebSocket 两个入口的会话归并。
     */
    Long findOrStartSession(Long userId, Long hostId);

    /** 校验调用方提供的会话确实属于当前用户与目标主机。 */
    void validateSessionAccess(Long sessionId, Long userId, Long hostId);

    /** 记录一条练习命令（按会话维度累计，seq 自增）。 */
    void recordCommand(Long sessionId, String content);

    /** 结束会话并评分落库（幂等）。 */
    void finishSession(Long sessionId);

    /**
     * 排行榜：按用户真实得分（exam_record）降序，补全用户名与并列名次。
     *
     * <p>V13 口径统一：数据源为 exam_record 的 COALESCE(manual_score, score)，
     * 不再使用 practice_session.score 的「命令数×时长」旧口径。
     */
    List<RankVO> rankList();

    /** 返回 SQL 限量后的排行榜前 N 名，避免先读取全量榜单。 */
    List<RankVO> rankTop(int limit);

    /** 排行榜明细：指定用户的已评分练习记录（与主榜同源，逐条得分之和 == 主榜总分）。 */
    List<RankRecordVO> listRankRecords(Long userId);
}
