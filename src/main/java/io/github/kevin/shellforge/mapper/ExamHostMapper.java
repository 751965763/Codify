package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamHost;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考试可用主机范围 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamHostMapper extends BaseMapper<ExamHost> {
}
