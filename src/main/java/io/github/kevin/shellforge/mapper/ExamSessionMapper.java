package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamSession;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学生考试作答主记录 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamSessionMapper extends BaseMapper<ExamSession> {
}
