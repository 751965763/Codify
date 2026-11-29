package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.projection.OrgUserCountProjection.Row;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户 Mapper。
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {

    List<Row> countByOrganization();

    /** 按组织与用户名/昵称关键字查询用户 ID，并限制返回数量。 */
    List<Long> selectIdsByOrgAndKeyword(@Param("orgId") Long orgId,
                                        @Param("keyword") String keyword,
                                        @Param("limit") int limit);

    /** 按组织查询用户 ID；orgId 为空表示未分组用户。 */
    List<Long> selectIdsByOrganization(@Param("orgId") Long orgId, @Param("limit") int limit);
}
