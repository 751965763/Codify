package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.ChapterRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.OrgRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.QuestionRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 上机题目 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 *
 * <p>复杂查询使用 XML 完成可见性过滤、分页、章节计数和解锁派生；Service 只组装 DTO。
 */
@Mapper
public interface ExamQuestionMapper extends BaseMapper<ExamQuestion> {

    /** 教师端题目分页；查询参数全部绑定，不使用 Wrapper 拼接。 */
    IPage<QuestionRow> selectQuestionPage(IPage<QuestionRow> page,
            @Param("keyword") String keyword, @Param("difficulty") String difficulty,
            @Param("isOnline") Boolean isOnline, @Param("chapterId") Long chapterId,
            @Param("questionType") String questionType);

    /** 上线题目列表：在 SQL 内完成组织/私有/公开范围过滤。 */
    List<QuestionRow> selectOnlineQuestions(@Param("userId") Long userId,
            @Param("orgId") Long orgId);

    /** 按启用章节及未分类组返回题目，计数与解锁态均由 SQL 计算。 */
    List<ChapterRow> selectOnlineChapterQuestions(@Param("userId") Long userId,
            @Param("orgId") Long orgId);

    /** 单题详情 enrichment，供管理详情和写操作响应复用。 */
    List<QuestionRow> selectQuestionRowsByIds(@Param("questionIds") List<Long> questionIds);

    /** 单题练习视图：同时返回上线状态和 SQL 判定的可见性。 */
    QuestionRow selectPracticeQuestion(@Param("id") Long id,
            @Param("userId") Long userId, @Param("orgId") Long orgId);

    /** 批量读取当前结果集中的题目组织关联，避免逐题查询。 */
    List<OrgRow> selectOrgsByQuestionIds(@Param("questionIds") List<Long> questionIds);
}
