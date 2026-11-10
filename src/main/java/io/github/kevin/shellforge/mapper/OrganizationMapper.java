package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.Organization;
import org.apache.ibatis.annotations.Mapper;

/**
 * 组织 Mapper。
 */
@Mapper
public interface OrganizationMapper extends BaseMapper<Organization> {
}
