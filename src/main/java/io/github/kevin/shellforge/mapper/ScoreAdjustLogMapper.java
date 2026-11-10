package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.ScoreAdjustLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 改分留痕 Mapper，继承 MyBatis-Plus {@link BaseMapper} 获得通用 CRUD。
 */
@Mapper
public interface ScoreAdjustLogMapper extends BaseMapper<ScoreAdjustLog> {
}
