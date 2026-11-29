package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.HostConvertMapper;
import io.github.kevin.codify.entity.AuthType;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.service.HostService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.web.dto.req.HostCreateRequest;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.dto.req.HostUpdateRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 主机业务服务实现（继承 {@link AbstractCrudService} + 多租户 userId 隔离 + 凭据 AES-GCM 加密）。
 *
 * <p>通用 CRUD 复用基类模板；差异逻辑通过钩子与自定义方法实现：
 * <ul>
 *   <li>凭据加密：toCreateEntity 加密敏感字段写入实体；applyUpdate 中非空前才重加密（配合 IGNORE 策略）</li>
 *   <li>多租户：toCreateEntity 注入当前用户 userId；list / list(groupId) 按 userId 过滤</li>
 *   <li>校验：beforeCreate / beforeUpdate 做认证方式一致性校验</li>
 *   <li>自定义：get / list / list(groupId) / loadDecrypted（内部接口，解密凭据供 SSH 连接）</li>
 * </ul>
 */
@Service
public class HostServiceImpl
        extends AbstractCrudService<Host, HostDTO, HostCreateRequest, HostUpdateRequest>
        implements HostService, HostServiceInternal {

    private final CryptoService cryptoService;
    private final HostConvertMapper hostConvertMapper;
    private final ExamAccessService examAccessService;

    public HostServiceImpl(HostMapper mapper, CryptoService cryptoService, HostConvertMapper hostConvertMapper,
                           ExamAccessService examAccessService) {
        super(mapper);
        this.cryptoService = cryptoService;
        this.hostConvertMapper = hostConvertMapper;
        this.examAccessService = examAccessService;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "主机";
    }

    @Override
    protected HostDTO toDTO(Host host) {
        return hostConvertMapper.toDTO(host);
    }

    @Override
    protected Host toCreateEntity(HostCreateRequest request) {
        Host host = hostConvertMapper.toEntity(request);
        host.setUserId(currentUserId());
        host.setPasswordEnc(encryptIfNeeded(request.getPassword()));
        host.setPrivateKeyEnc(encryptIfNeeded(request.getPrivateKey()));
        host.setPassphraseEnc(encryptIfNeeded(request.getPassphrase()));
        return host;
    }

    @Override
    protected void applyUpdate(HostUpdateRequest request, Host host) {
        hostConvertMapper.applyUpdate(request, host);
        // 仅在明文凭证非空时才重新加密，空则保持原值（配合 IGNORE 策略）
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            host.setPasswordEnc(encryptIfNeeded(request.getPassword()));
        }
        if (request.getPrivateKey() != null && !request.getPrivateKey().isBlank()) {
            host.setPrivateKeyEnc(encryptIfNeeded(request.getPrivateKey()));
        }
        if (request.getPassphrase() != null && !request.getPassphrase().isBlank()) {
            host.setPassphraseEnc(encryptIfNeeded(request.getPassphrase()));
        }
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(HostCreateRequest request) {
        validateCredentials(request.getAuthType(), request.getPassword(), request.getPrivateKey());
    }

    @Override
    protected void beforeUpdate(HostUpdateRequest request, Host host) {
        if (request.getAuthType() != null) {
            AuthType effectiveAuthType = request.getAuthType();
            validateCredentials(effectiveAuthType, request.getPassword(), request.getPrivateKey());
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public HostDTO get(Long id) {
        return toDTO(findOwnedById(id));
    }

    @Override
    @Transactional
    public HostDTO update(Long id, HostUpdateRequest request) {
        Host host = findOwnedById(id);
        beforeUpdate(request, host);
        applyUpdate(request, host);
        fillAuditOnUpdate(host);
        baseMapper.updateById(host);
        return toDTO(host);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Host host = findOwnedById(id);
        beforeDelete(host);
        baseMapper.deleteById(id);
        afterDelete(host);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostDTO> list() {
        return list(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostDTO> list(Long groupId) {
        Long userId = currentUserId();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        LambdaQueryWrapper<Host> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Host::getUserId, userId);
        if (groupId != null) {
            wrapper.eq(Host::getGroupId, groupId);
        }
        wrapper.orderByAsc(Host::getId);
        return toDTOList(baseMapper.selectList(wrapper));
    }

    @Override
    @Transactional(readOnly = true)
    public void authorizeAccess(Long userId, Long hostId) {
        findAuthorizedHost(userId, hostId);
    }

    @Override
    @Transactional(readOnly = true)
    public HostServiceInternal.Connection loadDecrypted(Long userId, Long hostId) {
        Host host = findAuthorizedHost(userId, hostId);
        return new HostServiceInternal.Connection(
                host.getId(), host.getUsername(), host.getIp(), host.getPort(), host.getAuthType().name(),
                cryptoService.decrypt(host.getPasswordEnc()),
                cryptoService.decrypt(host.getPrivateKeyEnc()),
                cryptoService.decrypt(host.getPassphraseEnc()));
    }

    // ==================== 私有方法 ====================

    private Host findAuthorizedHost(Long userId, Long hostId) {
        Host host = findById(hostId);
        if (!host.isEnabled()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "主机已停用");
        }
        boolean privileged = isSuperAdmin(userId);
        if (!privileged && (userId == null || !userId.equals(host.getUserId()))
                && !examAccessService.isHostSharedForUser(userId, hostId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该主机");
        }
        if (!examAccessService.isHostAllowedForUser(userId, hostId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "当前考试不允许连接该主机");
        }
        return host;
    }

    private Host findOwnedById(Long id) {
        Host host = findById(id);
        Long userId = currentUserId();
        if (isSuperAdmin() || userId != null && userId.equals(host.getUserId())) {
            return host;
        }
        throw new BusinessException(ApiCode.NOT_FOUND, resourceName() + "不存在: id=" + id);
    }

    private boolean isSuperAdmin() {
        return isSuperAdmin(currentUserId());
    }

    private boolean isSuperAdmin(Long userId) {
        if (userId == null) {
            return false;
        }
        try {
            return StpUtil.hasRole(userId, "super-admin");
        } catch (Exception ignored) {
            return false;
        }
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景
        }
        return null;
    }

    private String encryptIfNeeded(String plain) {
        if (plain == null || plain.isEmpty()) {
            return null;
        }
        return cryptoService.encrypt(plain);
    }

    private void validateCredentials(AuthType authType, String password, String privateKey) {
        if (authType == AuthType.PASSWORD) {
            if (password == null || password.isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "密码认证方式下必须填写密码");
            }
        } else if (authType == AuthType.KEY) {
            if (privateKey == null || privateKey.isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "密钥认证方式下必须填写私钥");
            }
        }
    }
}
