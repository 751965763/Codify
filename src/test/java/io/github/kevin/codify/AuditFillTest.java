package io.github.kevin.codify;

import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * {@link AbstractCrudService} 审计字段兜底填充逻辑的纯单测（无 Spring / 无 DB）。
 *
 * <p>仅测试 {@code fillAuditOnCreate} / {@code fillAuditOnUpdate} 两个 protected 方法；
 * 涉及 Mapper / DB 的 {@code findById} / {@code create} 等不在本测试范围。
 * 用一个实现 {@code HasAudit} 的最简实体 {@link Role} 作为载体，子类仅暴露需要验证的方法。
 */
class AuditFillTest {

    /** 极简测试用子类：复用 Role（实现 HasAudit），仅暴露审计填充方法。 */
    static class TestAuditService
            extends AbstractCrudService<Role, RoleDTO, RoleCreateRequest, RoleUpdateRequest> {

        TestAuditService(RoleMapper mapper) {
            super(mapper);
        }

        @Override
        protected RoleDTO toDTO(Role entity) {
            return null;
        }

        @Override
        protected Role toCreateEntity(RoleCreateRequest request) {
            return null;
        }

        @Override
        protected void applyUpdate(RoleUpdateRequest request, Role entity) {
            // 不参与审计测试
        }

        @Override
        protected String resourceName() {
            return "role";
        }

        /** 暴露 protected 的审计填充方法供测试调用。 */
        void invokeFillOnCreate(Role entity) {
            fillAuditOnCreate(entity);
        }

        void invokeFillOnUpdate(Role entity) {
            fillAuditOnUpdate(entity);
        }
    }

    private final TestAuditService service = new TestAuditService(mock(RoleMapper.class));

    @Test
    void fillAuditOnCreate_fillsNullTimestamps() {
        Role role = new Role();
        assertNull(role.getCreatedAt());
        assertNull(role.getUpdatedAt());

        service.invokeFillOnCreate(role);

        assertNotNull(role.getCreatedAt(), "createdAt 应为 null 时填充");
        assertNotNull(role.getUpdatedAt(), "updatedAt 应为 null 时填充");
    }

    @Test
    void fillAuditOnCreate_doesNotOverwriteExistingCreatedAt() {
        Role role = new Role();
        LocalDateTime fixed = LocalDateTime.of(2000, 1, 1, 0, 0);
        role.setCreatedAt(fixed);
        role.setUpdatedAt(null); // updatedAt 仍为空

        service.invokeFillOnCreate(role);

        assertEquals(fixed, role.getCreatedAt(), "已非 null 的 createdAt 不应被覆盖");
        assertNotNull(role.getUpdatedAt(), "updatedAt 仍应被填充");
    }

    @Test
    void fillAuditOnUpdate_alwaysRefreshesUpdatedAt() {
        Role role = new Role();
        LocalDateTime old = LocalDateTime.of(2000, 1, 1, 0, 0);
        role.setCreatedAt(old);
        role.setUpdatedAt(old);

        service.invokeFillOnUpdate(role);

        assertNotNull(role.getUpdatedAt());
        assertTrue(role.getUpdatedAt().isAfter(old),
                "fillAuditOnUpdate 应总是刷新 updatedAt 为晚于旧值的时间");
        assertEquals(old, role.getCreatedAt(), "更新不应改动 createdAt");
    }

    @Test
    void fillAuditOnUpdate_refreshesWhenUpdatedAtNull() {
        Role role = new Role();
        role.setCreatedAt(LocalDateTime.of(2000, 1, 1, 0, 0));
        // updatedAt 为 null
        service.invokeFillOnUpdate(role);

        assertNotNull(role.getUpdatedAt(), "updatedAt 为 null 时仍应被填充为当前时间");
    }
}
