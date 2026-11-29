package io.github.kevin.codify;

import io.github.kevin.codify.converter.OrganizationConvertMapper;
import io.github.kevin.codify.converter.PermissionConvertMapper;
import io.github.kevin.codify.converter.RoleConvertMapper;
import io.github.kevin.codify.converter.UserConvertMapper;
import io.github.kevin.codify.entity.Organization;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.web.dto.req.OrganizationCreateRequest;
import io.github.kevin.codify.web.dto.resp.OrganizationDTO;
import io.github.kevin.codify.web.dto.req.PermissionCreateRequest;
import io.github.kevin.codify.web.dto.resp.PermissionDTO;
import io.github.kevin.codify.web.dto.req.PermissionUpdateRequest;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import io.github.kevin.codify.web.dto.req.UserCreateRequest;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.dto.req.UserUpdateRequest;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MapStruct 转换器纯单元测试（无 Spring 上下文，离线可跑）。
 *
 * <p>用 {@code Mappers.getMapper(...)} 获取实现，验证各模块 DTO/请求 ↔ 实体的字段映射，
 * 重点确认 {@code @Mapping(ignore=true)} 的字段被正确忽略、{@code applyUpdate} 的
 * {@code NullValuePropertyMappingStrategy=IGNORE} 行为符合预期。
 */
class MapStructConversionTest {

    private final RoleConvertMapper roleMapper = Mappers.getMapper(RoleConvertMapper.class);
    private final UserConvertMapper userMapper = Mappers.getMapper(UserConvertMapper.class);
    private final OrganizationConvertMapper orgMapper = Mappers.getMapper(OrganizationConvertMapper.class);
    private final PermissionConvertMapper permMapper = Mappers.getMapper(PermissionConvertMapper.class);

    // ==================== Role ====================

    @Test
    void role_toEntity_ignoresIdAndAuditFields() {
        RoleCreateRequest req = new RoleCreateRequest();
        req.setName("admin");
        req.setCode("ADMIN");
        req.setDescription("desc");
        req.setStatus(1);

        Role role = roleMapper.toEntity(req);

        assertEquals("admin", role.getName());
        assertEquals("ADMIN", role.getCode());
        assertEquals("desc", role.getDescription());
        assertEquals(1, role.getStatus());
        assertNull(role.getId(), "id 应被 ignore");
        assertNull(role.getCreatedAt(), "createdAt 应被 ignore");
        assertNull(role.getUpdatedAt(), "updatedAt 应被 ignore");
    }

    @Test
    void role_toDTO_ignoresPermissionIds() {
        Role role = new Role();
        role.setId(7L);
        role.setName("admin");
        role.setCode("ADMIN");
        role.setDescription("desc");
        role.setStatus(1);
        role.setCreatedAt(LocalDateTime.now());
        role.setUpdatedAt(LocalDateTime.now());

        RoleDTO dto = roleMapper.toDTO(role);

        assertEquals(7L, dto.getId());
        assertEquals("admin", dto.getName());
        assertEquals("ADMIN", dto.getCode());
        assertEquals("desc", dto.getDescription());
        assertEquals(1, dto.getStatus());
        assertNull(dto.getPermissionIds(), "permissionIds 由 Service 回填，转换层应忽略（null）");
    }

    @Test
    void role_applyUpdate_doesNotOverwriteNullSourceFields() {
        Role role = new Role();
        role.setName("old");
        role.setCode("OLD");
        role.setDescription("old desc");
        role.setStatus(1);

        RoleUpdateRequest req = new RoleUpdateRequest();
        req.setName("new"); // 仅更新 name，其余为 null

        roleMapper.applyUpdate(req, role);

        assertEquals("new", role.getName(), "非 null 字段应被覆盖");
        assertEquals("OLD", role.getCode(), "null 源字段不应覆盖原值");
        assertEquals("old desc", role.getDescription(), "null 源字段不应覆盖原值");
        assertEquals(1, role.getStatus(), "null 源字段不应覆盖原值");
    }

    // ==================== User ====================

    @Test
    void user_toEntity_ignoresEntityOnlyFields() {
        UserCreateRequest req = new UserCreateRequest();
        req.setUsername("bob");
        req.setNickname("Bob");
        req.setPassword("secret");
        req.setStatus(1);
        req.setEmail("bob@x.com");
        req.setPhone("123");
        req.setOrgId(5L);

        User user = userMapper.toEntity(req);

        assertEquals("bob", user.getUsername());
        assertEquals("Bob", user.getNickname());
        assertEquals(1, user.getStatus());
        assertEquals("bob@x.com", user.getEmail());
        assertEquals("123", user.getPhone());
        assertEquals(5L, user.getOrgId());
        // 实体独有字段必须被忽略，不能报错也不能被错误赋值
        assertNull(user.getPasswordEnc(), "passwordEnc 由 Service 加密写入，应忽略");
        assertNull(user.getCreatedBy(), "createdBy 应忽略");
        assertNull(user.getId(), "id 应忽略");
        assertNull(user.getCreatedAt(), "createdAt 应忽略");
        assertNull(user.getUpdatedAt(), "updatedAt 应忽略");
        assertNull(user.getLastLoginTime(), "lastLoginTime 请求中不存在，应保持 null");
    }

    @Test
    void user_toDTO_ignoresRoleIdsAndOrgName() {
        User user = new User();
        user.setId(3L);
        user.setUsername("bob");
        user.setNickname("Bob");
        user.setStatus(1);

        UserDTO dto = userMapper.toDTO(user);

        assertEquals(3L, dto.getId());
        assertEquals("bob", dto.getUsername());
        assertEquals("Bob", dto.getNickname());
        assertNull(dto.getRoleIds(), "roleIds 由 Service 批量回填，应忽略（null）");
        assertNull(dto.getOrgName(), "orgName 由 Service 批量回填，应忽略（null）");
        // 敏感字段 passwordEnc 在 DTO 中根本不存在 → 确认不会泄漏
    }

    @Test
    void user_applyUpdate_mergesNonNullFieldsAndProtectsServiceOwnedFields() {
        User user = new User();
        user.setId(3L);
        user.setUsername("bob");
        user.setNickname("Old Bob");
        user.setPasswordEnc("existing-hash");
        user.setStatus(1);
        user.setEmail("old@example.com");
        user.setOrgId(5L);
        user.setCreatedBy(9L);
        LocalDateTime createdAt = LocalDateTime.now().minusDays(1);
        LocalDateTime updatedAt = LocalDateTime.now().minusHours(1);
        user.setCreatedAt(createdAt);
        user.setUpdatedAt(updatedAt);

        UserUpdateRequest req = new UserUpdateRequest();
        req.setNickname("New Bob");
        req.setPassword("must-not-bypass-service-encryption");
        req.setStatus(0);

        userMapper.applyUpdate(req, user);

        assertEquals("New Bob", user.getNickname(), "非 null 请求字段应更新");
        assertEquals(0, user.getStatus(), "非 null 请求字段应更新");
        assertEquals("bob", user.getUsername(), "null 字段应保留原值");
        assertEquals("old@example.com", user.getEmail(), "null 字段应保留原值");
        assertEquals(5L, user.getOrgId(), "null 字段应保留原值");
        assertEquals("existing-hash", user.getPasswordEnc(), "密码必须留给 Service 加密，不得直接覆盖");
        assertEquals(3L, user.getId(), "id 必须保持原值");
        assertEquals(9L, user.getCreatedBy(), "createdBy 必须保持原值");
        assertEquals(createdAt, user.getCreatedAt(), "createdAt 必须保持原值");
        assertEquals(updatedAt, user.getUpdatedAt(), "updatedAt 必须保持原值");
    }

    // ==================== Organization ====================

    @Test
    void organization_toEntity_ignoresIdAndAuditFields() {
        OrganizationCreateRequest req = new OrganizationCreateRequest();
        req.setName("org1");
        req.setCode("ORG1");
        req.setDescription("d");
        req.setStatus(1);

        Organization org = orgMapper.toEntity(req);

        assertEquals("org1", org.getName());
        assertEquals("ORG1", org.getCode());
        assertEquals("d", org.getDescription());
        assertEquals(1, org.getStatus());
        assertNull(org.getId(), "id 应被 ignore");
        assertNull(org.getCreatedAt(), "createdAt 应被 ignore");
        assertNull(org.getUpdatedAt(), "updatedAt 应被 ignore");
    }

    @Test
    void organization_toDTO_ignoresUserCount() {
        Organization org = new Organization();
        org.setId(2L);
        org.setName("org1");
        org.setCode("ORG1");
        org.setDescription("d");
        org.setStatus(1);

        OrganizationDTO dto = orgMapper.toDTO(org);

        assertEquals(2L, dto.getId());
        assertEquals("org1", dto.getName());
        assertEquals("ORG1", dto.getCode());
        assertNull(dto.getUserCount(), "userCount 由 Service 聚合回填，应忽略（null）");
    }

    // ==================== Permission ====================

    @Test
    void permission_toEntity_ignoresIdAndAuditFields() {
        PermissionCreateRequest req = new PermissionCreateRequest();
        req.setCode("host:add");
        req.setName("新增主机");
        req.setType("MENU");
        req.setMenuId(10L);
        req.setSort(1);
        req.setStatus(1);

        Permission perm = permMapper.toEntity(req);

        assertEquals("host:add", perm.getCode());
        assertEquals("新增主机", perm.getName());
        assertEquals("MENU", perm.getType());
        assertEquals(10L, perm.getMenuId());
        assertEquals(1, perm.getSort());
        assertEquals(1, perm.getStatus());
        assertNull(perm.getId(), "id 应被 ignore");
        assertNull(perm.getCreatedAt(), "createdAt 应被 ignore");
        assertNull(perm.getUpdatedAt(), "updatedAt 应被 ignore");
    }

    @Test
    void permission_toDTO_ignoresMenuNameAndChildren() {
        Permission perm = new Permission();
        perm.setId(4L);
        perm.setCode("host:add");
        perm.setName("新增主机");
        perm.setType("MENU");
        perm.setMenuId(10L);
        perm.setSort(1);
        perm.setStatus(1);

        PermissionDTO dto = permMapper.toDTO(perm);

        assertEquals(4L, dto.getId());
        assertEquals("host:add", dto.getCode());
        assertEquals("新增主机", dto.getName());
        assertEquals("MENU", dto.getType());
        assertEquals(10L, dto.getMenuId());
        assertNull(dto.getMenuName(), "menuName 由 Service 回填，应忽略（null）");
        assertNotNull(dto.getChildren(), "children 被 ignore，保留默认空列表");
        assertTrue(dto.getChildren().isEmpty(), "children 不应被填充");
    }

    @Test
    void permission_applyUpdate_overridesNonNullAndKeepsTypeImmutable() {
        Permission perm = new Permission();
        perm.setCode("host:add");
        perm.setName("old");
        perm.setType("MENU");
        perm.setMenuId(10L);
        perm.setStatus(1);

        PermissionUpdateRequest req = new PermissionUpdateRequest();
        req.setName("new");
        req.setStatus(0); // 覆盖 status

        permMapper.applyUpdate(req, perm);

        assertEquals("new", perm.getName(), "非 null 字段应被覆盖");
        assertEquals(0, perm.getStatus(), "非 null 字段应被覆盖");
        assertEquals("MENU", perm.getType(), "type 在更新时不可变（被 ignore），保持原值");
        assertEquals(10L, perm.getMenuId(), "null 源字段不应覆盖原值");
    }

    @Test
    void permission_applyUpdate_keepsOriginalWhenSourceNull() {
        Permission perm = new Permission();
        perm.setCode("host:add");
        perm.setName("keep");
        perm.setType("BUTTON");
        perm.setMenuId(10L);
        perm.setSort(5);
        perm.setStatus(1);

        PermissionUpdateRequest req = new PermissionUpdateRequest(); // 全 null

        permMapper.applyUpdate(req, perm);

        assertEquals("keep", perm.getName());
        assertEquals("BUTTON", perm.getType());
        assertEquals(10L, perm.getMenuId());
        assertEquals(5, perm.getSort());
        assertEquals(1, perm.getStatus());
        assertFalse(perm.getCode().isEmpty());
    }
}
