package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.projection.WorkspacePreviewTarget;
import io.github.kevin.codify.mapper.projection.WorkspaceTemplateTarget;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 工作空间 Mapper。 */
@Mapper
public interface WorkspaceMapper extends BaseMapper<Workspace> {

    /** 查询活跃窗口内最近活跃的工作区。 */
    List<Workspace> selectActive(@Param("activeAfter") LocalDateTime activeAfter,
                                 @Param("limit") int limit);

    List<WorkspaceTemplateTarget> selectLegacyTemplateTargets(
            @Param("afterId") long afterId, @Param("limit") int limit);

    List<WorkspacePreviewTarget> selectPreviewTargets(
            @Param("afterId") long afterId, @Param("limit") int limit);
}
