package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.PracticeSession;
import io.github.kevin.codify.mapper.projection.RankPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 练习会话 Mapper，含排行榜与按用户查询等自定义方法。
 */
@Mapper
public interface PracticeSessionMapper extends BaseMapper<PracticeSession> {

    /**
     * 按用户聚合有效会话数与会话总分（score 非空），按总分降序。
     *
     * <p><b>V13 起不再供排行榜使用</b>：practice_session.score 是「命令数×时长」估算分，
     * 与 exam_record 的真实评分不一致。排行榜现用 {@link ExamRecordMapper#rankList()}。
     * 本方法保留供会话维度统计/对账使用。
     */
    List<RankPO> rankList();

    /**
     * 查询指定用户的全部练习会话（按开始时间倒序）。
     */
    List<PracticeSession> listByUser(@Param("userId") Long userId);

    /** 查询指定用户与主机下最近一条指定状态的练习会话。 */
    PracticeSession selectLatestByUserHostAndStatus(@Param("userId") Long userId,
                                                    @Param("hostId") Long hostId,
                                                    @Param("status") String status,
                                                    @Param("limit") int limit);

    /** 查询指定用户与主机下最近一条创建于 cutoff 之后的活跃会话。 */
    PracticeSession selectLatestActiveByUserHost(@Param("userId") Long userId,
                                                 @Param("hostId") Long hostId,
                                                 @Param("statuses") List<String> statuses,
                                                 @Param("createdAfter") LocalDateTime createdAfter,
                                                 @Param("limit") int limit);

    /** 查询指定用户与主机下最近一条创建于 cutoff 之后的会话（不限状态）。 */
    PracticeSession selectLatestRecentByUserHost(@Param("userId") Long userId,
                                                 @Param("hostId") Long hostId,
                                                 @Param("createdAfter") LocalDateTime createdAfter,
                                                 @Param("limit") int limit);
}
