package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.RoleConvertMapper;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.security.RbacMutationPolicy;
import io.github.kevin.codify.service.RoleService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 角色业务服务实现（RBAC）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；差异逻辑（编码唯一性校验、删除前级联清理
 * {@code role_permission}、权限分配、permissionIds 批量回填防 N+1）通过钩子方法与自定义方法实现。
 */
@Service
public class RoleServiceImpl
        extends AbstractCrudService<Role, RoleDTO, RoleCreateRequest, RoleUpdateRequest>
        implements RoleService {

    private final RolePermissionMapper rolePermissionMapper;
    private final RoleConvertMapper roleConvertMapper;
    private final RbacMutationPolicy rbacMutationPolicy;

    public RoleServiceImpl(RoleMapper mapper, RolePermissionMapper rolePermissionMapper,
                           RoleConvertMapper roleConvertMapper, RbacMutationPolicy rbacMutationPolicy) {
        super(mapper);
        this.rolePermissionMapper = rolePermissionMapper;
        this.roleConvertMapper = roleConvertMapper;
        this.rbacMutationPolicy = rbacMutationPolicy;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "角色";
    }

    @Override
    protected RoleDTO toDTO(Role role) {
        return roleConvertMapper.toDTO(role);
    }

    @Override
    protected Role toCreateEntity(RoleCreateRequest request) {
        return roleConvertMapper.toEntity(request);
    }

    @Override
    protected void applyUpdate(RoleUpdateRequest request, Role role) {
        roleConvertMapper.applyUpdate(request, role);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(RoleCreateRequest request) {
        rbacMutationPolicy.assertCanCreateRole(request.getCode());
        boolean exists = baseMapper.exists(
                new LambdaQueryWrapper<Role>().eq(Role::getCode, request.getCode()));
        if (exists) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "角色编码已存在: " + request.getCode());
        }
    }

    @Override
    protected void beforeUpdate(RoleUpdateRequest request, Role role) {
        rbacMutationPolicy.assertCanMutateRole(role);
        if (request.getCode() != null && !request.getCode().equals(role.getCode())) {
            rbacMutationPolicy.assertCanCreateRole(request.getCode());
            boolean exists = baseMapper.exists(
                    new LambdaQueryWrapper<Role>().eq(Role::getCode, request.getCode()));
            if (exists) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "角色编码已存在: " + request.getCode());
            }
        }
    }

    @Override
    protected void beforeDelete(Role role) {
        rbacMutationPolicy.assertCanMutateRole(role);
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>()
                        .eq(RolePermission::getRoleId, role.getId()));
    }

    // ==================== 特有业务方法 ====================

    @Override
    @Transactional(readOnly = true)
    public PageResult<RoleDTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<Role> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Role::getName, keyword)
                    .or()
                    .like(Role::getCode, keyword));
        }
        wrapper.orderByDesc(Role::getId);

        IPage<Role> page = page(current, size, wrapper);
        Page<RoleDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toDTOList(page.getRecords()));
        return PageResult.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoleDTO> list() {
        List<Role> roles = baseMapper.selectList(
                new LambdaQueryWrapper<Role>().orderByDesc(Role::getId));
        return toDTOList(roles);
    }

    @Override
    @Transactional
    public void assignPermissions(Long roleId, List<Long> permissionIds) {
        Role role = findById(roleId); // 复用父类存在性校验
        rbacMutationPolicy.assertCanMutateRole(role);
        rbacMutationPolicy.assertPermissionIdsAssignable(permissionIds);

        // 先删后插
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>()
                        .eq(RolePermission::getRoleId, roleId));

        if (permissionIds != null && !permissionIds.isEmpty()) {
            for (Long permissionId : permissionIds) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(roleId);
                rp.setPermissionId(permissionId);
                rolePermissionMapper.insert(rp);
            }
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 批量转换 + 一次 IN 查询填充权限ID（解决逐条 toDTO 的 N+1 问题）。
     */
    @Override
    protected List<RoleDTO> toDTOList(List<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }

        // 1. 基础字段转换（permissionIds 暂空）
        List<RoleDTO> dtos = roles.stream()
                .map(roleConvertMapper::toDTO)
                .toList();

        // 2. 一次 IN 查询获取所有角色的权限映射
        List<Long> roleIds = roles.stream().map(Role::getId).toList();
        Map<Long, List<Long>> permMap = rolePermissionMapper
                .selectList(new LambdaQueryWrapper<RolePermission>()
                        .in(RolePermission::getRoleId, roleIds))
                .stream()
                .collect(Collectors.groupingBy(
                        RolePermission::getRoleId,
                        Collectors.mapping(RolePermission::getPermissionId,
                                Collectors.toList())));

        // 3. 批量回填
        dtos.forEach(dto ->
                dto.setPermissionIds(permMap.getOrDefault(dto.getId(), List.of())));

        return dtos;
    }
}
