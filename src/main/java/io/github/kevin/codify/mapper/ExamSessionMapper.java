package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.ExamSession;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 学生考试作答主记录 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamSessionMapper extends BaseMapper<ExamSession> {

    /** 查询指定用户在某场考试的一条会话，保持原查询无排序语义。 */
    ExamSession selectByExamAndUser(@Param("examId") Long examId,
                                    @Param("userId") Long userId,
                                    @Param("limit") int limit);

    /** 查询用户最近一条尚未截止的进行中考试会话。 */
    ExamSession selectActiveByUser(@Param("userId") Long userId,
                                   @Param("status") String status,
                                   @Param("deadlineAfter") LocalDateTime deadlineAfter,
                                   @Param("limit") int limit);

    ExamSession selectForUpdate(@Param("id") Long id);

    List<Long> selectExpiredIds(@Param("status") String status,
                                @Param("now") LocalDateTime now,
                                @Param("limit") int limit);

    /** 查询用户全部尚未截止的进行中考试会话。 */
    List<ExamSession> selectActiveListByUser(@Param("userId") Long userId,
                                             @Param("status") String status,
                                             @Param("deadlineAfter") LocalDateTime deadlineAfter);
}
