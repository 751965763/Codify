package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.HostConvertMapper;
import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.security.CryptoService;
import io.github.kevin.shellforge.service.HostService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.HostCreateRequest;
import io.github.kevin.shellforge.web.dto.HostDTO;
import io.github.kevin.shellforge.web.dto.HostUpdateRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
 *   <li>自定义：get / list / list(groupId) / loadDecrypted（解密凭据供 SSH 连接）</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class HostServiceImpl
        extends AbstractCrudService<Host, HostDTO, HostCreateRequest, HostUpdateRequest>
        implements HostService {

    private final CryptoService cryptoService;
    private final HostConvertMapper hostConvertMapper;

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
        return getOne(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostDTO> list() {
        return list(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostDTO> list(Long groupId) {
        LambdaQueryWrapper<Host> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Host::getUserId, currentUserId());
        if (groupId != null) {
            wrapper.eq(Host::getGroupId, groupId);
        }
        wrapper.orderByAsc(Host::getId);
        return baseMapper.selectList(wrapper).stream()
                .map(this::toDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Host loadDecrypted(Long id) {
        Host host = findById(id);
        host.setPassword(cryptoService.decrypt(host.getPasswordEnc()));
        host.setPrivateKey(cryptoService.decrypt(host.getPrivateKeyEnc()));
        host.setPassphrase(cryptoService.decrypt(host.getPassphraseEnc()));
        return host;
    }

    // ==================== 私有方法 ====================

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
