package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Host;
import org.apache.ibatis.annotations.Mapper;

/**
 * 主机 Mapper。
 */
@Mapper
public interface HostMapper extends BaseMapper<Host> {
}
