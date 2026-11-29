package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Organization;
import org.apache.ibatis.annotations.Mapper;

/**
 * 组织 Mapper。
 */
@Mapper
public interface OrganizationMapper extends BaseMapper<Organization> {
}
