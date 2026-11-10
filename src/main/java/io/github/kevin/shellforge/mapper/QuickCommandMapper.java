package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.QuickCommand;
import org.apache.ibatis.annotations.Mapper;

/** 快速命令 Mapper。 */
@Mapper
public interface QuickCommandMapper extends BaseMapper<QuickCommand> {}
