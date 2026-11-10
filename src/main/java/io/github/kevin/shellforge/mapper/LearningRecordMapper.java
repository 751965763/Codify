package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.LearningRecord;
import org.apache.ibatis.annotations.Mapper;

/** 学习记录 Mapper。 */
@Mapper
public interface LearningRecordMapper extends BaseMapper<LearningRecord> {}
