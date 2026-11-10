package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.SysMenu;
import org.apache.ibatis.annotations.Mapper;

/**
 * 菜单 Mapper（V8 新增）。
 */
@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {
}
