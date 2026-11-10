package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.UserConvertMapper;
import io.github.kevin.shellforge.entity.Organization;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.entity.UserRole;
import io.github.kevin.shellforge.mapper.OrganizationMapper;
import io.github.kevin.shellforge.mapper.UserRoleMapper;
import io.github.kevin.shellforge.service.UserService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.UserCreateRequest;
import io.github.kevin.shellforge.web.dto.UserDTO;
import io.github.kevin.shellforge.web.dto.UserUpdateRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户业务服务实现（RBAC 用户管理增强）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；差异逻辑（用户名唯一性校验、删除前级联清理
 * {@code user_role}、密码 BCrypt 加密、orgName + roleIds 批量回填防 N+1）通过钩子方法与自定义方法实现。
 *
 * <p>密码统一使用 {@link BCryptPasswordEncoder} 加密存储；分配角色通过先删后插 {@code user_role} 关联表实现。
 * 创建/更新透传 {@code orgId}，并在 DTO 中回填组织名称与角色 id 列表。
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl
        extends AbstractCrudService<User, UserDTO, UserCreateRequest, UserUpdateRequest>
        implements UserService {

    private final UserRoleMapper userRoleMapper;
    private final OrganizationMapper organizationMapper;
    private final UserConvertMapper userConvertMapper;

    /** 注入 BCrypt 密码编码器（Bean 定义于 SecurityConfig）。 */
    private final BCryptPasswordEncoder passwordEncoder;

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "用户";
    }

    @Override
    protected UserDTO toDTO(User user) {
        UserDTO dto = userConvertMapper.toDTO(user);
        dto.setOrgName(resolveOrgName(user.getOrgId()));
        dto.setRoleIds(roleIdsOf(user.getId()));
        return dto;
    }

    @Override
    protected User toCreateEntity(UserCreateRequest request) {
        User user = userConvertMapper.toEntity(request);
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        user.setLoginFailCount(0);
        user.setPasswordEnc(passwordEncoder.encode(request.getPassword()));
        return user;
    }

    @Override
    protected void applyUpdate(UserUpdateRequest request, User user) {
        userConvertMapper.applyUpdate(request, user);
        // password 非空才重新加密，空则保持原值（配合 IGNORE 策略）
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPasswordEnc(passwordEncoder.encode(request.getPassword()));
        }
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(UserCreateRequest request) {
        boolean exists = baseMapper.exists(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()));
        if (exists) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "用户名已存在: " + request.getUsername());
        }
    }

    @Override
    protected void beforeDelete(User user) {
        userRoleMapper.delete(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, user.getId()));
    }

    // ==================== 接口特有方法（供鉴权 / 其他 Service） ====================

    @Override
    public User getByUsername(String username) {
        return baseMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
    }

    @Override
    public User getById(Long id) {
        return baseMapper.selectById(id);
    }

    @Override
    public void updateLastLogin(Long userId) {
        User user = new User();
        user.setId(userId);
        user.setLastLoginTime(LocalDateTime.now());
        baseMapper.updateById(user);
    }

    @Override
    public void saveOrUpdate(User user) {
        if (user.getId() == null) {
            fillAuditOnCreate(user);
            baseMapper.insert(user);
        } else {
            fillAuditOnUpdate(user);
            baseMapper.updateById(user);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public IPage<UserDTO> getUserPage(String keyword, Long orgId, long current, long size) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(User::getUsername, keyword)
                    .or()
                    .like(User::getNickname, keyword));
        }
        if (orgId != null) {
            wrapper.eq(User::getOrgId, orgId);
        }
        wrapper.orderByDesc(User::getId);

        IPage<User> page = baseMapper.selectPage(new Page<>(current, size), wrapper);
        List<UserDTO> dtoList = toDTOListWithRolesAndOrg(page.getRecords());

        IPage<UserDTO> result = new Page<>(current, size, page.getTotal());
        result.setRecords(dtoList);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDTO> list() {
        List<User> users = baseMapper.selectList(
                new LambdaQueryWrapper<User>().orderByDesc(User::getId));
        return toDTOListWithRolesAndOrg(users);
    }

    @Override
    @Transactional
    public void assignRoles(Long userId, List<Long> roleIds) {
        findById(userId); // 复用父类存在性校验

        // 先删后插
        userRoleMapper.delete(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId));

        if (roleIds != null) {
            for (Long roleId : roleIds) {
                UserRole ur = new UserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                userRoleMapper.insert(ur);
            }
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 修改当前登录用户密码：校验旧密码正确、新密码不得与旧密码相同后，以 BCrypt 加密写入。
     */
    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = findById(userId);
        if (!passwordEncoder.matches(oldPassword, user.getPasswordEnc())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "旧密码不正确");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordEnc())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "新密码不能与旧密码相同");
        }
        User update = new User();
        update.setId(userId);
        update.setPasswordEnc(passwordEncoder.encode(newPassword));
        baseMapper.updateById(update);
    }

    /**
     * 批量转换 + 一次 IN 查询填充 roleIds、一次 IN 查询填充 orgName（解决逐条 toDTO 的 N+1 问题）。
     */
    private List<UserDTO> toDTOListWithRolesAndOrg(List<User> users) {
        if (users == null || users.isEmpty()) {
            return List.of();
        }

        List<UserDTO> dtos = users.stream()
                .map(userConvertMapper::toDTO)
                .toList();

        // 1. 批量 roleIds
        List<Long> userIds = users.stream().map(User::getId).toList();
        Map<Long, List<Long>> roleMap = userRoleMapper
                .selectList(new LambdaQueryWrapper<UserRole>().in(UserRole::getUserId, userIds))
                .stream()
                .collect(Collectors.groupingBy(
                        UserRole::getUserId,
                        Collectors.mapping(UserRole::getRoleId, Collectors.toList())));

        // 2. 批量 orgName
        List<Long> orgIds = users.stream()
                .map(User::getOrgId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> orgNameMap = orgIds.isEmpty() ? Map.of() :
                organizationMapper.selectBatchIds(orgIds).stream()
                        .collect(Collectors.toMap(Organization::getId, Organization::getName));

        // 3. 批量回填
        dtos.forEach(dto -> {
            dto.setRoleIds(roleMap.getOrDefault(dto.getId(), List.of()));
            dto.setOrgName(dto.getOrgId() == null ? null : orgNameMap.get(dto.getOrgId()));
        });

        return dtos;
    }

    /** 查询用户已分配的角色 id 列表。 */
    private List<Long> roleIdsOf(Long userId) {
        return userRoleMapper
                .selectList(new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId))
                .stream()
                .map(UserRole::getRoleId)
                .toList();
    }

    /** 由组织 id 解析组织名称；组织不存在或用户未归属组织时返回 null。 */
    private String resolveOrgName(Long orgId) {
        if (orgId == null) {
            return null;
        }
        Organization org = organizationMapper.selectById(orgId);
        return org == null ? null : org.getName();
    }
}
