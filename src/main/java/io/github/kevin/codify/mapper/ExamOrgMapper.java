package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.ExamOrg;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考试发布组织范围 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ExamOrgMapper extends BaseMapper<ExamOrg> {
}
