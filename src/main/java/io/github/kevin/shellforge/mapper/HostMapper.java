package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.Host;
import org.apache.ibatis.annotations.Mapper;

/**
 * 主机 Mapper。
 */
@Mapper
public interface HostMapper extends BaseMapper<Host> {
}
