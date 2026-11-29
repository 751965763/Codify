package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.LearningRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 学习记录 Mapper。 */
@Mapper
public interface LearningRecordMapper extends BaseMapper<LearningRecord> {

    Integer selectMaxAccumulatedDurationSec(@Param("cardId") Long cardId);
}
