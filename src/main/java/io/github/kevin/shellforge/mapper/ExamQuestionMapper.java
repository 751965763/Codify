package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamQuestion;
import org.apache.ibatis.annotations.Mapper;

/**
 * 上机题目 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamQuestionMapper extends BaseMapper<ExamQuestion> {
}
