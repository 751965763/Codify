package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.PracticeCommand;
import org.apache.ibatis.annotations.Mapper;

/**
 * 练习命令 Mapper。
 */
@Mapper
public interface PracticeCommandMapper extends BaseMapper<PracticeCommand> {
}
