package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamQuestionRef;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考试-题目关联 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamQuestionRefMapper extends BaseMapper<ExamQuestionRef> {
}
