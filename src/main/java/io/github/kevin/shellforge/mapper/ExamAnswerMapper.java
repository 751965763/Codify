package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamAnswer;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学生逐题作答 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamAnswerMapper extends BaseMapper<ExamAnswer> {
}
