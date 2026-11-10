package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.PracticeSession;
import io.github.kevin.shellforge.web.vo.RankVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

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
    @Select("SELECT user_id AS userId, COUNT(*) AS sessionCount, SUM(score) AS totalScore "
            + "FROM practice_session WHERE score IS NOT NULL GROUP BY user_id ORDER BY totalScore DESC")
    List<RankVO> rankList();

    /**
     * 查询指定用户的全部练习会话（按开始时间倒序）。
     */
    @Select("SELECT * FROM practice_session WHERE user_id = #{userId} ORDER BY start_time DESC")
    List<PracticeSession> listByUser(@Param("userId") Long userId);
}
