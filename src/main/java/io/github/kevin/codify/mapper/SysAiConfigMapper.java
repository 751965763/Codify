package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.SysAiConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 配置 Mapper（V7 新增）。
 */
@Mapper
public interface SysAiConfigMapper extends BaseMapper<SysAiConfig> {
}
