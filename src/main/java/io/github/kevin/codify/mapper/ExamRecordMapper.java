package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.mapper.projection.RankPO;
import io.github.kevin.codify.mapper.projection.RankRecordPO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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
     *   <li>仅统计 score 或 manual_score 非空的记录（未评分的 IN_PROGRESS 不参与排名）；</li>
     *   <li>在聚合结果上计算稠密排名，并 JOIN 用户表返回用户名与昵称。</li>
     * </ul>
     */
    List<RankPO> rankList();

    /** 排行榜前 N 行：窗口排名计算完成后由 SQL LIMIT，并返回用户名与昵称。 */
    List<RankPO> rankTop(@Param("limit") int limit);

    /**
     * 排行榜明细：指定用户的已评分练习记录（与主榜同源同口径）。
     */
    List<RankRecordPO> listRankRecords(@Param("userId") Long userId);

    /** 复用指定用户、题目、主机下最近一条进行中的练习记录。 */
    ExamRecord selectLatestInProgress(@Param("userId") Long userId,
                                      @Param("questionId") Long questionId,
                                      @Param("hostId") Long hostId,
                                      @Param("status") String status,
                                      @Param("limit") int limit);

    /**
     * 复用代码练习下最近一条未结束的练习记录（进行中或已撤回）。
     *
     * <p>{@link #selectLatestInProgress} 以 {@code host_id = #{hostId}} 等值匹配，
     * 代码练习不绑定主机（host_id 为空）永不命中，故单独提供本查询；工作区按
     * (用户, 课程) 唯一，带 workspace_id 可避免跨课程复用同一条记录。
     */
    ExamRecord selectLatestOpenCodePractice(@Param("userId") Long userId,
                                            @Param("questionId") Long questionId,
                                            @Param("workspaceId") Long workspaceId,
                                            @Param("statuses") List<String> statuses,
                                            @Param("limit") int limit);
}
