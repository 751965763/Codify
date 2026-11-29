package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.DetailRow;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.GroupRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ExamStatisticsMapper {

    long countTotal(@Param("scope") String scope, @Param("scopeOrgId") Long scopeOrgId,
                    @Param("scopeUserId") Long scopeUserId);

    List<GroupRow> groupByOrg(@Param("scope") String scope, @Param("scopeOrgId") Long scopeOrgId,
                             @Param("scopeUserId") Long scopeUserId);

    List<GroupRow> groupByChapter(@Param("scope") String scope, @Param("scopeOrgId") Long scopeOrgId,
                                  @Param("scopeUserId") Long scopeUserId);

    List<GroupRow> groupByStatus(@Param("scope") String scope, @Param("scopeOrgId") Long scopeOrgId,
                                 @Param("scopeUserId") Long scopeUserId);

    Page<DetailRow> selectDetail(Page<DetailRow> page, @Param("scope") String scope,
                                 @Param("scopeOrgId") Long scopeOrgId,
                                 @Param("scopeUserId") Long scopeUserId,
                                 @Param("dimension") String dimension,
                                 @Param("groupId") Long groupId,
                                 @Param("status") String status,
                                 @Param("nullStatus") boolean nullStatus);
}
