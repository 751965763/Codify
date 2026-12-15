package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.projection.WorkspaceManageRow;
import io.github.kevin.codify.mapper.projection.WorkspacePreviewTarget;
import io.github.kevin.codify.mapper.projection.WorkspaceTemplateTarget;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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

    /** 管理端：按课程列出工作区，并附带学生信息与提交/快照计数。 */
    @Select("""
            SELECT w.id AS id,
                   w.user_id AS userId,
                   COALESCE(NULLIF(u.nickname, ''), u.username) AS studentName,
                   u.username AS username,
                   w.namespace AS namespace,
                   w.size_bytes AS sizeBytes,
                   w.last_active_at AS lastActiveAt,
                   w.created_at AS createdAt,
                   (SELECT COUNT(*) FROM code_submission s WHERE s.workspace_id = w.id) AS submissionCount,
                   (SELECT COUNT(*) FROM code_snapshot cs WHERE cs.workspace_id = w.id) AS snapshotCount
            FROM ws_workspace w
            LEFT JOIN `user` u ON u.id = w.user_id
            WHERE w.course_id = #{courseId}
            ORDER BY w.user_id ASC
            """)
    List<WorkspaceManageRow> selectManageRows(@Param("courseId") Long courseId);

    /** 工作区下的作业提交数（删除前审计/提示用）。 */
    @Select("SELECT COUNT(*) FROM code_submission WHERE workspace_id = #{workspaceId}")
    long countSubmissions(@Param("workspaceId") Long workspaceId);

    /** 删除工作区的浏览器错误采集（易失运行数据）。 */
    @Delete("DELETE FROM browser_error WHERE workspace_id = #{workspaceId}")
    int deleteBrowserErrors(@Param("workspaceId") Long workspaceId);

    /** 删除工作区的编辑会话留痕（易失运行数据）。 */
    @Delete("DELETE FROM ws_session WHERE workspace_id = #{workspaceId}")
    int deleteSessions(@Param("workspaceId") Long workspaceId);
}
