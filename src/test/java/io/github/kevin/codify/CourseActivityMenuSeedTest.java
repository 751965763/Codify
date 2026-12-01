package io.github.kevin.codify;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.SysMenu;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduTeacherCourseMapper;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import io.github.kevin.codify.startup.DataInitializer;
import io.github.kevin.codify.workspace.WorkspaceService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("DataInitializer：课程活动菜单结构")
class CourseActivityMenuSeedTest {

    @Test
    @DisplayName("启动时固定菜单归属与顺序并清理已迁空旧模块")
    void movesMenusAndRemovesOnlyEmptyLegacyModules() {
        SysMenuMapper menuMapper = mock(SysMenuMapper.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DataInitializer initializer = new DataInitializer(
                mock(UserMapper.class), mock(RoleMapper.class), mock(UserRoleMapper.class),
                mock(PermissionMapper.class), mock(RolePermissionMapper.class), menuMapper,
                mock(BCryptPasswordEncoder.class), jdbcTemplate, mock(EduCourseMapper.class),
                mock(EduClassMapper.class), mock(EduEnrollmentMapper.class),
                mock(EduTeacherCourseMapper.class), mock(EduAssignmentMapper.class),
                mock(WorkspaceService.class));

        when(menuMapper.selectOne(any())).thenAnswer(invocation -> {
            String moduleName = stringParam(invocation.getArgument(0));
            return switch (moduleName) {
                case "教学管理" -> module(3L, moduleName);
                case "课程活动" -> module(4L, moduleName);
                default -> null;
            };
        });
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any())).thenReturn(0L);
        when(jdbcTemplate.queryForList(anyString(), eq(Long.class))).thenReturn(List.of(91L));

        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 0);
        ReflectionTestUtils.invokeMethod(initializer, "ensureCourseActivityMenuStructure", now);

        verify(jdbcTemplate).update(contains("SET module_icon"), eq("lucide:graduation-cap"),
                eq(3), eq(now), eq(3L));
        verify(jdbcTemplate).update(contains("SET module_icon"), eq("lucide:calendar-check"),
                eq(4), eq(now), eq(4L));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(3L), eq(25), eq(now), eq("/chapters"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(10), eq(now),
                eq("/assignments/manage"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(15), eq(now),
                eq("/course-templates"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(20), eq(now),
                eq("/exam/questions"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(30), eq(now),
                eq("/exam/list"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(40), eq(now),
                eq("/my-exam"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(50), eq(now),
                eq("/exam/records"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(60), eq(now),
                eq("/exam/statistics"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(70), eq(now),
                eq("/exam/manage"));
        verify(jdbcTemplate).update(contains("SET parent_id"), eq(4L), eq(80), eq(now),
                eq("/exam/files"));
        verify(jdbcTemplate).update("DELETE FROM sys_menu WHERE id = ?", 91L);
    }

    private static SysMenu module(Long id, String name) {
        SysMenu module = new SysMenu();
        module.setId(id);
        module.setModuleName(name);
        module.setParentId(0L);
        return module;
    }

    private static String stringParam(QueryWrapper<?> wrapper) {
        wrapper.getSqlSegment();
        return wrapper.getParamNameValuePairs().values().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .findFirst()
                .orElseThrow();
    }
}
