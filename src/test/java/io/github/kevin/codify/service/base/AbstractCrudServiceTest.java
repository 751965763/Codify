package io.github.kevin.codify.service.base;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AbstractCrudServiceTest {

    @Mock
    private BaseMapper<Role> mapper;

    private TestCrudService service;

    @BeforeEach
    void setUp() {
        service = new TestCrudService(mapper);
    }

    @Test
    void create_runsHooksInOrderAndFillsAuditFields() {
        RoleCreateRequest request = createRequest();
        when(mapper.insert(any(Role.class))).thenAnswer(invocation -> {
            service.events.add("insert");
            Role role = invocation.getArgument(0);
            role.setId(1L);
            return 1;
        });

        RoleDTO result = service.create(request);

        assertEquals(List.of("beforeCreate", "toCreateEntity", "insert", "afterCreate", "toDTO"),
                service.events);
        ArgumentCaptor<Role> inserted = ArgumentCaptor.forClass(Role.class);
        verify(mapper).insert(inserted.capture());
        Role role = inserted.getValue();
        assertNotNull(role.getCreatedAt());
        assertNotNull(role.getUpdatedAt());
        assertEquals(1L, result.getId());
        assertEquals("管理员", result.getName());
        assertEquals("ADMIN", result.getCode());
    }

    @Test
    void update_runsHooksInOrderAndRefreshesAuditTimestamp() {
        LocalDateTime createdAt = LocalDateTime.of(2020, 1, 1, 0, 0);
        Role existing = role(1L, "旧名称");
        existing.setCreatedAt(createdAt);
        RoleUpdateRequest request = new RoleUpdateRequest();
        request.setName("新名称");
        when(mapper.selectById(1L)).thenReturn(existing);
        when(mapper.updateById(existing)).thenAnswer(invocation -> {
            service.events.add("updateById");
            return 1;
        });

        RoleDTO result = service.update(1L, request);

        assertEquals(List.of("beforeUpdate", "applyUpdate", "updateById", "toDTO"), service.events);
        assertEquals("新名称", existing.getName());
        assertEquals(createdAt, existing.getCreatedAt());
        assertNotNull(existing.getUpdatedAt());
        assertTrue(existing.getUpdatedAt().isAfter(createdAt));
        assertEquals("新名称", result.getName());
        verify(mapper).updateById(existing);
    }

    @Test
    void delete_runsHooksInOrder() {
        Role existing = role(1L, "管理员");
        when(mapper.selectById(1L)).thenReturn(existing);
        when(mapper.deleteById(1L)).thenAnswer(invocation -> {
            service.events.add("deleteById");
            return 1;
        });

        service.delete(1L);

        assertEquals(List.of("beforeDelete", "deleteById", "afterDelete"), service.events);
        verify(mapper).deleteById(1L);
    }

    @Test
    void beforeCreateFailure_stopsTemplateBeforeTouchingMapper() {
        BusinessException failure = new BusinessException(ApiCode.VALIDATION_ERROR, "编码已存在");
        service.beforeCreateFailure = failure;

        BusinessException thrown = assertThrows(BusinessException.class, () -> service.create(createRequest()));

        assertSame(failure, thrown);
        assertEquals(List.of("beforeCreate"), service.events);
        verifyNoInteractions(mapper);
    }

    @Test
    void mapperFailure_stopsAfterHooksAndIsPropagated() {
        IllegalStateException failure = new IllegalStateException("数据库不可用");
        when(mapper.insert(any(Role.class))).thenAnswer(invocation -> {
            service.events.add("insert");
            throw failure;
        });

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.create(createRequest()));

        assertSame(failure, thrown);
        assertEquals(List.of("beforeCreate", "toCreateEntity", "insert"), service.events);
    }

    @Test
    void missingEntity_stopsUpdateDeleteAndGetWithoutSideEffects() {
        RoleUpdateRequest updateRequest = new RoleUpdateRequest();
        updateRequest.setName("新名称");

        BusinessException updateFailure = assertThrows(BusinessException.class,
                () -> service.update(99L, updateRequest));
        BusinessException deleteFailure = assertThrows(BusinessException.class,
                () -> service.delete(99L));
        BusinessException getFailure = assertThrows(BusinessException.class,
                () -> service.getOne(99L));

        assertEquals(ApiCode.NOT_FOUND, updateFailure.getCode());
        assertEquals(ApiCode.NOT_FOUND, deleteFailure.getCode());
        assertEquals(ApiCode.NOT_FOUND, getFailure.getCode());
        assertEquals("角色不存在: id=99", getFailure.getMessage());
        assertTrue(service.events.isEmpty());
        verify(mapper, times(3)).selectById(99L);
        verify(mapper, never()).updateById(any(Role.class));
        verify(mapper, never()).deleteById(any(Long.class));
    }

    @Test
    void toDTOList_defaultHookHandlesEmptyInputAndConvertsInOrder() {
        assertTrue(service.convertList(null).isEmpty());
        assertTrue(service.convertList(List.of()).isEmpty());
        verifyNoInteractions(mapper);

        List<RoleDTO> result = service.convertList(List.of(role(1L, "一"), role(2L, "二")));

        assertEquals(List.of(1L, 2L), result.stream().map(RoleDTO::getId).toList());
        assertEquals(List.of("toDTO", "toDTO"), service.events);
    }

    @ParameterizedTest
    @CsvSource({
            "-5, 1",
            "0, 1",
            "1, 1",
            "20, 20",
            "100, 100",
            "101, 100",
            "9223372036854775807, 100"
    })
    void page_clampsSizeAndPreservesCurrentAndWrapper(long requestedSize, long expectedSize) {
        Wrapper<Role> wrapper = new LambdaQueryWrapper<Role>().eq(Role::getStatus, 1);
        when(mapper.selectPage(any(), same(wrapper))).thenAnswer(invocation -> {
            IPage<Role> requestedPage = invocation.getArgument(0);
            assertEquals(3L, requestedPage.getCurrent());
            assertEquals(expectedSize, requestedPage.getSize());
            return requestedPage;
        });

        IPage<Role> result = service.queryPage(3L, requestedSize, wrapper);

        assertEquals(3L, result.getCurrent());
        assertEquals(expectedSize, result.getSize());
        verify(mapper).selectPage(any(), same(wrapper));
    }

    @Test
    void page_propagatesMapperFailure() {
        Wrapper<Role> wrapper = new LambdaQueryWrapper<>();
        IllegalStateException failure = new IllegalStateException("分页查询失败");
        when(mapper.selectPage(any(), same(wrapper))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.queryPage(1L, 20L, wrapper)));
    }

    private RoleCreateRequest createRequest() {
        RoleCreateRequest request = new RoleCreateRequest();
        request.setName("管理员");
        request.setCode("ADMIN");
        request.setDescription("测试角色");
        return request;
    }

    private Role role(Long id, String name) {
        Role role = new Role();
        role.setId(id);
        role.setName(name);
        role.setCode("ROLE_" + id);
        return role;
    }

    /** 记录模板方法与钩子的真实调用顺序，并暴露 protected 工具方法。 */
    static class TestCrudService extends AbstractCrudService<Role, RoleDTO, RoleCreateRequest, RoleUpdateRequest> {

        final List<String> events = new ArrayList<>();
        RuntimeException beforeCreateFailure;

        TestCrudService(BaseMapper<Role> mapper) {
            super(mapper);
        }

        @Override
        protected RoleDTO toDTO(Role entity) {
            events.add("toDTO");
            RoleDTO dto = new RoleDTO();
            dto.setId(entity.getId());
            dto.setName(entity.getName());
            dto.setCode(entity.getCode());
            dto.setDescription(entity.getDescription());
            dto.setStatus(entity.getStatus());
            dto.setCreatedAt(entity.getCreatedAt());
            dto.setUpdatedAt(entity.getUpdatedAt());
            return dto;
        }

        @Override
        protected Role toCreateEntity(RoleCreateRequest request) {
            events.add("toCreateEntity");
            Role role = new Role();
            role.setName(request.getName());
            role.setCode(request.getCode());
            role.setDescription(request.getDescription());
            role.setStatus(request.getStatus());
            return role;
        }

        @Override
        protected void applyUpdate(RoleUpdateRequest request, Role entity) {
            events.add("applyUpdate");
            if (request.getName() != null) {
                entity.setName(request.getName());
            }
            if (request.getCode() != null) {
                entity.setCode(request.getCode());
            }
            if (request.getDescription() != null) {
                entity.setDescription(request.getDescription());
            }
            if (request.getStatus() != null) {
                entity.setStatus(request.getStatus());
            }
        }

        @Override
        protected String resourceName() {
            return "角色";
        }

        @Override
        protected void beforeCreate(RoleCreateRequest request) {
            events.add("beforeCreate");
            if (beforeCreateFailure != null) {
                throw beforeCreateFailure;
            }
        }

        @Override
        protected void beforeUpdate(RoleUpdateRequest request, Role entity) {
            events.add("beforeUpdate");
        }

        @Override
        protected void beforeDelete(Role entity) {
            events.add("beforeDelete");
        }

        @Override
        protected void afterCreate(Role entity) {
            events.add("afterCreate");
        }

        @Override
        protected void afterDelete(Role entity) {
            events.add("afterDelete");
        }

        List<RoleDTO> convertList(List<Role> entities) {
            return toDTOList(entities);
        }

        IPage<Role> queryPage(long current, long size, Wrapper<Role> wrapper) {
            return page(current, size, wrapper);
        }
    }
}
