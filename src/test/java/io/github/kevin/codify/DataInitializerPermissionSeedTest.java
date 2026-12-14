package io.github.kevin.codify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("DataInitializer：自助权限幂等 seed 与最小角色授权")
class DataInitializerPermissionSeedTest {

    private static final Set<String> SELF_PERMISSIONS = Set.of(
            "self:profile:view", "self:password:update", "self:dashboard:view",
            "self:progress:view", "self:learning:manage", "self:browser-error:report",
            "self:watermark:view", "self:image:upload", "self:share:access",
            "self:snapshot:manage", "self:help:manage",
            "self:message:view", "self:message:update");

    @Test
    void repeatedSeedAddsSelfAndStudentExamPermissionsWithoutManagementGrants() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        RoleMapper roleMapper = mock(RoleMapper.class);
        DataInitializer initializer = new DataInitializer(
                mock(UserMapper.class), roleMapper, mock(UserRoleMapper.class), permissionMapper,
                rolePermissionMapper, mock(SysMenuMapper.class), mock(BCryptPasswordEncoder.class),
                mock(JdbcTemplate.class), mock(EduCourseMapper.class), mock(EduClassMapper.class),
                mock(EduEnrollmentMapper.class), mock(EduTeacherCourseMapper.class),
                mock(EduAssignmentMapper.class), mock(WorkspaceService.class));

        Role superAdmin = role(9L, "super-admin");
        Role teacher = role(1L, "teacher");
        Role student = role(2L, "student");
        when(roleMapper.selectOne(any())).thenAnswer(invocation -> {
            String code = stringParam(invocation.getArgument(0));
            return switch (code) {
                case "teacher" -> teacher;
                case "student" -> student;
                default -> throw new AssertionError("未预期角色 " + code);
            };
        });

        Map<String, Permission> permissions = new HashMap<>();
        Map<Long, String> codeByPermissionId = new HashMap<>();
        Map<Long, Set<String>> grantsByRole = new HashMap<>();
        Set<String> rolePermissionKeys = new HashSet<>();
        AtomicLong permissionIds = new AtomicLong(100);
        AtomicInteger permissionInserts = new AtomicInteger();
        AtomicInteger grantInserts = new AtomicInteger();

        when(permissionMapper.selectOne(any())).thenAnswer(invocation ->
                permissions.get(stringParam(invocation.getArgument(0))));
        when(permissionMapper.insert(any(Permission.class))).thenAnswer(invocation -> {
            Permission permission = invocation.<Permission>getArgument(0);
            permission.setId(permissionIds.incrementAndGet());
            permissions.put(permission.getCode(), permission);
            codeByPermissionId.put(permission.getId(), permission.getCode());
            permissionInserts.incrementAndGet();
            return 1;
        });
        when(rolePermissionMapper.selectCount(any())).thenAnswer(invocation -> {
            List<Long> ids = parameters(invocation.getArgument(0)).stream()
                    .filter(Number.class::isInstance)
                    .map(value -> ((Number) value).longValue())
                    .toList();
            Long roleId = ids.stream().filter(grantsByRole::containsKey).findFirst().orElse(null);
            Long permissionId = ids.stream().filter(codeByPermissionId::containsKey)
                    .findFirst().orElse(null);
            boolean granted = roleId != null && permissionId != null
                    && grantsByRole.get(roleId).contains(codeByPermissionId.get(permissionId));
            return granted ? 1L : 0L;
        });
        when(rolePermissionMapper.insert(any(RolePermission.class))).thenAnswer(invocation -> {
            RolePermission grant = invocation.<RolePermission>getArgument(0);
            String key = Stream.of(grant.getRoleId(), grant.getPermissionId())
                    .map(Object::toString)
                    .sorted()
                    .collect(Collectors.joining(":"));
            rolePermissionKeys.add(key);
            grantsByRole.computeIfAbsent(grant.getRoleId(), ignored -> new HashSet<>())
                    .add(codeByPermissionId.get(grant.getPermissionId()));
            grantInserts.incrementAndGet();
            return 1;
        });

        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < 2; i++) {
            ReflectionTestUtils.invokeMethod(initializer, "ensureAllPermissionCodes", superAdmin, now);
            ReflectionTestUtils.invokeMethod(initializer, "ensureTeachingRoles", now);
        }

        assertTrue(permissions.keySet().containsAll(SELF_PERMISSIONS));
        assertTrue(permissions.keySet().containsAll(Set.of(
                "exam:take", "exam:result:view", "ssh-known-host:list", "ssh-known-host:manage")));
        assertEquals(permissions.size(), permissionInserts.get(), "重复启动不得重复插入权限码");
        assertEquals(rolePermissionKeys.size(), grantInserts.get(), "重复启动不得重复授权");

        Set<String> studentCodes = grantsByRole.get(student.getId());
        assertTrue(studentCodes.containsAll(SELF_PERMISSIONS));
        assertTrue(studentCodes.containsAll(Set.of(
                "edu:course:mine", "edu:workspace:open", "edu:assignment:view",
                "edu:submission:create", "exam:list", "exam:practice", "exam:take",
                "exam:result:view", "exam:record:list")));
        assertTrue(grantsByRole.get(teacher.getId()).containsAll(SELF_PERMISSIONS));
        assertFalse(studentCodes.stream().anyMatch(code ->
                code.startsWith("user:") || code.startsWith("role:") || code.startsWith("menu:")
                        || code.startsWith("permission:") || code.startsWith("organization:")
                        || code.startsWith("edu:course:list") || code.startsWith("edu:assignment:list")
                        || code.startsWith("edu:course-template:")
                        || code.startsWith("edu:submission:list") || code.startsWith("exam:paper:")
                        || code.startsWith("exam:question:") || code.startsWith("edu:group:")));
        assertTrue(grantsByRole.get(teacher.getId()).containsAll(Set.of(
                "edu:course-template:list", "edu:course-template:add",
                "edu:course-template:update", "edu:course-template:delete",
                "edu:group:list", "edu:group:add", "edu:group:edit", "edu:group:remove",
                "edu:group:member:add", "edu:group:member:remove")));
    }

    private static Role role(Long id, String code) {
        Role role = new Role();
        role.setId(id);
        role.setCode(code);
        return role;
    }

    private static String stringParam(QueryWrapper<?> wrapper) {
        wrapper.getSqlSegment();
        return wrapper.getParamNameValuePairs().values().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .findFirst()
                .orElseThrow();
    }

    private static List<Object> parameters(QueryWrapper<?> wrapper) {
        wrapper.getSqlSegment();
        return new ArrayList<>(wrapper.getParamNameValuePairs().values());
    }
}
