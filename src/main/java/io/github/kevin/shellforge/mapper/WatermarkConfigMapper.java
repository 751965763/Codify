package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.WatermarkConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * 水印配置 Mapper（单行配置表，仅用 BaseMapper 通用方法）。
 */
@Mapper
public interface WatermarkConfigMapper extends BaseMapper<WatermarkConfig> {
}
