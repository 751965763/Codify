package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.RolePermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-权限关联 Mapper。
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermission> {
}
