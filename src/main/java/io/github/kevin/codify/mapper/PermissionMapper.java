package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Permission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 权限 Mapper。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {
}
