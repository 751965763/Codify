package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Exam;
import org.apache.ibatis.annotations.Mapper;

/**
 * 上机考试 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamMapper extends BaseMapper<Exam> {
}
