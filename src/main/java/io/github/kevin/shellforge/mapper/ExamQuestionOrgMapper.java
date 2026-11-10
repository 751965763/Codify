package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ExamQuestionOrg;
import org.apache.ibatis.annotations.Mapper;

/**
 * 上机题目-组织关联 Mapper。
 */
@Mapper
public interface ExamQuestionOrgMapper extends BaseMapper<ExamQuestionOrg> {
}
