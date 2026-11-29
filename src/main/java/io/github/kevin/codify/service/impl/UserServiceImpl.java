package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.UserConvertMapper;
import io.github.kevin.codify.entity.Organization;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.entity.UserRole;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import io.github.kevin.codify.security.RbacMutationPolicy;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.UserCreateRequest;
import io.github.kevin.codify.web.dto.resp.UserCredentialsDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.dto.resp.UserImportResult;
import io.github.kevin.codify.web.dto.req.UserImportRow;
import io.github.kevin.codify.web.dto.req.UserUpdateRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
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
public class UserServiceImpl
        extends AbstractCrudService<User, UserDTO, UserCreateRequest, UserUpdateRequest>
        implements UserService {

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final OrganizationMapper organizationMapper;
    private final UserConvertMapper userConvertMapper;

    /** 注入 BCrypt 密码编码器（Bean 定义于 SecurityConfig）。 */
    private static final java.security.SecureRandom SECURE_RANDOM = new java.security.SecureRandom();
    private final BCryptPasswordEncoder passwordEncoder;
    private final io.github.kevin.codify.service.RefreshTokenService refreshTokenService;
    private final RbacMutationPolicy rbacMutationPolicy;

    public UserServiceImpl(UserMapper mapper, UserRoleMapper userRoleMapper, RoleMapper roleMapper,
                           OrganizationMapper organizationMapper, UserConvertMapper userConvertMapper,
                           BCryptPasswordEncoder passwordEncoder,
                           io.github.kevin.codify.service.RefreshTokenService refreshTokenService,
                           RbacMutationPolicy rbacMutationPolicy) {
        super(mapper);
        this.userMapper = mapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.organizationMapper = organizationMapper;
        this.userConvertMapper = userConvertMapper;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.rbacMutationPolicy = rbacMutationPolicy;
    }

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

    @Override
    protected void beforeUpdate(UserUpdateRequest request, User user) {
        assertCanMutateUser(user);
    }

    @Override
    protected void afterUpdate(User user, UserUpdateRequest request) {
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            refreshTokenService.revokeAll(user.getId());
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
        assertCanMutateUser(user);
        userRoleMapper.delete(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, user.getId()));
    }

    // ==================== 接口特有方法（供鉴权 / 其他 Service） ====================

    @Transactional(readOnly = true)
    private User getByUsername(String username) {
        return baseMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
    }

    @Transactional(readOnly = true)
    private User getById(Long id) {
        return baseMapper.selectById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO getUserDTOById(Long id) {
        User user = getById(id);
        return user == null ? null : toDTO(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserCredentialsDTO getCredentialsByUsername(String username) {
        User user = getByUsername(username);
        return user == null ? null : new UserCredentialsDTO(
                user.getId(), user.getUsername(), user.getNickname(),
                user.getStatus(), user.getPasswordEnc());
    }

    @Override
    @Transactional
    public void updateLastLogin(Long userId) {
        User user = new User();
        user.setId(userId);
        user.setLastLoginTime(LocalDateTime.now());
        baseMapper.updateById(user);
    }

    @Transactional
    private void saveOrUpdate(User user) {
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
    public PageResult<UserDTO> getUserPage(String keyword, Long orgId, long current, long size) {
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

        IPage<User> page = page(current, size, wrapper);
        Page<UserDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toDTOList(page.getRecords()));
        return PageResult.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDTO> list() {
        List<User> users = baseMapper.selectList(
                new LambdaQueryWrapper<User>().orderByDesc(User::getId));
        return toDTOList(users);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDTO> listByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return baseMapper.selectBatchIds(ids).stream().map(userConvertMapper::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> listIdsByOrganization(Long orgId) {
        return userMapper.selectIdsByOrganization(orgId, 5000);
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        return baseMapper.selectCount(null);
    }

    @Override
    @Transactional
    public void assignRoles(Long userId, List<Long> roleIds) {
        User user = findById(userId); // 复用父类存在性校验
        assertCanMutateUser(user);
        List<Role> roles = roleIds == null || roleIds.isEmpty()
                ? List.of() : roleMapper.selectBatchIds(roleIds);
        rbacMutationPolicy.assertRolesAssignable(roles);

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

    // ==================== 批量导入 ====================

    @Override
    @Transactional
    public UserImportResult importUsers(List<UserImportRow> rows) {
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "导入内容为空");
        }
        if (rows.size() > 500) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "单次最多导入 500 行");
        }

        // 组织名称 -> id（同名取第一个，避免逐行查库）
        List<String> orgNames = rows.stream()
                .map(UserImportRow::orgName)
                .filter(n -> n != null && !n.isBlank())
                .map(String::trim).distinct().toList();
        Map<String, Long> orgIdByName = orgNames.isEmpty() ? Map.of()
                : organizationMapper.selectList(
                        new LambdaQueryWrapper<Organization>().in(Organization::getName, orgNames))
                .stream().collect(Collectors.toMap(
                        Organization::getName, Organization::getId, (a, b) -> a));

        String initialPassword = generateTempPassword();
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            UserImportRow row = rows.get(i);
            String username = row.username() == null ? "" : row.username().trim();
            if (username.isEmpty()) {
                skipped++;
                addImportError(errors, "第 " + (i + 1) + " 行：用户名为空");
                continue;
            }
            if (getByUsername(username) != null) {
                skipped++;
                addImportError(errors, username + "：用户名已存在");
                continue;
            }
            String orgName = row.orgName() == null ? "" : row.orgName().trim();
            Long orgId = null;
            if (!orgName.isEmpty()) {
                orgId = orgIdByName.get(orgName);
                if (orgId == null) {
                    skipped++;
                    addImportError(errors, username + "：所属组织不存在（" + orgName + "）");
                    continue;
                }
            }
            String nickname = row.nickname() == null ? "" : row.nickname().trim();
            UserCreateRequest request = new UserCreateRequest();
            request.setUsername(username);
            request.setNickname(nickname.isEmpty() ? username : nickname);
            request.setPassword(initialPassword);
            request.setStatus(1);
            request.setOrgId(orgId);
            try {
                create(request);
                imported++;
            } catch (BusinessException e) {
                skipped++;
                addImportError(errors, username + "：" + e.getMessage());
            }
        }
        return new UserImportResult(imported, skipped, errors, initialPassword);
    }

    /** 错误明细最多保留 50 条，避免超大响应。 */
    private void addImportError(List<String> errors, String message) {
        if (errors.size() < 50) {
            errors.add(message);
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 修改当前登录用户密码：校验旧密码正确、新密码不得与旧密码相同后，以 BCrypt 加密写入。
     */
    @Override
    @Transactional
    public String resetPasswordByAdmin(Long userId, String newPassword) {
        User user = getById(userId);
        if (user == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "用户不存在");
        }
        assertCanMutateUser(user);
        String temp = (newPassword == null || newPassword.isBlank())
                ? generateTempPassword() : newPassword;
        user.setPasswordEnc(passwordEncoder.encode(temp));
        if (baseMapper.updateById(user) != 1) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "密码重置失败");
        }
        // 撤销该用户全部刷新令牌：旧会话即使未过期也无法再续期（FR-01-02）
        refreshTokenService.revokeAll(userId);
        return temp;
    }

    private void assertCanMutateUser(User user) {
        if (rbacMutationPolicy.isSuperAdmin()) {
            return;
        }
        List<Long> roleIds = roleIdsOf(user.getId());
        if (!roleIds.isEmpty()) {
            rbacMutationPolicy.assertRolesAssignable(roleMapper.selectBatchIds(roleIds));
        }
    }

    /** 12 位随机临时密码（去易混淆字符）。 */
    private String generateTempPassword() {
        String alphabet = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    @Transactional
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
        if (baseMapper.updateById(update) != 1) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "密码修改失败");
        }
        // 改密成功后撤销全部刷新令牌，防止旧会话继续续期。
        refreshTokenService.revokeAll(userId);
    }

    /**
     * 批量转换 + 一次 IN 查询填充 roleIds、一次 IN 查询填充 orgName（解决逐条 toDTO 的 N+1 问题）。
     */
    @Override
    protected List<UserDTO> toDTOList(List<User> users) {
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
