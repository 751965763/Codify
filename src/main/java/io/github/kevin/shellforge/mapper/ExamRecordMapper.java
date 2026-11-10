package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.web.vo.RankRecordVO;
import io.github.kevin.shellforge.web.vo.RankVO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 上机练习记录 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 *
 * <p>V13 排行榜口径统一：排行榜与明细均取自本表（真实评分结果），
 * 不再使用 practice_session.score（命令数×时长基础分的旧口径）。
 */
@Mapper
public interface ExamRecordMapper extends BaseMapper<ExamRecord> {

    /**
     * 排行榜主榜：按用户聚合「已评分练习记录」的真实得分。
     *
     * <p>口径说明：
     * <ul>
     *   <li>得分取 {@code COALESCE(manual_score, score)}，教师改分后立即生效；</li>
     *   <li>排除考试作答凭证（{@code exam_answer_id IS NULL}）——考试得分在
     *       exam_session / exam_answer 体系，交卷时明确不写 exam_record.score；</li>
     *   <li>仅统计 score 或 manual_score 非空的记录（未评分的 IN_PROGRESS 不参与排名）。</li>
     * </ul>
     */
    @Select("SELECT r.user_id AS userId, COUNT(*) AS sessionCount, "
            + "SUM(COALESCE(r.manual_score, r.score)) AS totalScore "
            + "FROM exam_record r "
            + "WHERE r.exam_answer_id IS NULL "
            + "AND (r.score IS NOT NULL OR r.manual_score IS NOT NULL) "
            + "GROUP BY r.user_id "
            + "ORDER BY totalScore DESC")
    List<RankVO> rankList();

    /**
     * 排行榜明细：指定用户的已评分练习记录（与主榜同源同口径）。
     */
    @Select("SELECT r.id AS recordId, q.title AS questionTitle, "
            + "h.name AS hostName, h.ip AS hostIp, "
            + "r.start_time AS startTime, r.duration_sec AS durationSec, "
            + "r.score AS score, r.manual_score AS manualScore, "
            + "COALESCE(r.manual_score, r.score) AS displayScore, r.status AS status "
            + "FROM exam_record r "
            + "LEFT JOIN exam_question q ON q.id = r.question_id "
            + "LEFT JOIN host h ON h.id = r.host_id "
            + "WHERE r.user_id = #{userId} "
            + "AND r.exam_answer_id IS NULL "
            + "AND (r.score IS NOT NULL OR r.manual_score IS NOT NULL) "
            + "ORDER BY r.start_time DESC")
    List<RankRecordVO> listRankRecords(@Param("userId") Long userId);
}
