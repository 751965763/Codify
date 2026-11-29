package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.JSchException;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SshKnownHost;
import io.github.kevin.codify.mapper.SshKnownHostMapper;
import io.github.kevin.codify.service.SshKnownHostService;
import io.github.kevin.codify.service.SshKnownHostService.StoredSshHostKey;
import io.github.kevin.codify.ssh.SshHostKeys;
import io.github.kevin.codify.ssh.SshHostKeys.Address;
import io.github.kevin.codify.web.dto.req.SshKnownHostRequest;
import io.github.kevin.codify.web.vo.SshKnownHostVO;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 主机密钥显式登记、轮换和只读校验实现。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SshKnownHostServiceImpl implements SshKnownHostService {

    private final SshKnownHostMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<SshKnownHostVO> list() {
        return mapper.selectList(new QueryWrapper<SshKnownHost>()
                        .orderByAsc("host", "port"))
                .stream()
                .map(SshKnownHostServiceImpl::toVO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SshKnownHostVO get(Long id) {
        return toVO(requireById(id));
    }

    @Override
    @Transactional
    public SshKnownHostVO register(SshKnownHostRequest request, Long operatorId) {
        validateRequest(request);
        Address address = SshHostKeys.address(request.getHost(), request.getPort());
        byte[] keyBlob = parsePublicKey(request, address);
        String algorithm = normalizeAlgorithm(request.getAlgorithm());
        String fingerprint = SshHostKeys.sha256(keyBlob);

        SshKnownHost existing = findByAddress(address);
        if (existing != null) {
            if (fingerprint.equals(existing.getFingerprint())) {
                // 显式重复登记幂等返回，普通连接路径永远走不到这里。
                return toVO(existing);
            }
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该 host+port 已登记不同主机密钥；如确认轮换，请使用更新接口并提交当前指纹");
        }

        SshKnownHost entity = new SshKnownHost();
        entity.setHost(address.host());
        entity.setPort(address.port());
        entity.setAlgorithm(algorithm);
        entity.setKeyBase64(Base64.getEncoder().encodeToString(keyBlob));
        entity.setFingerprint(fingerprint);
        entity.setRegisteredAt(LocalDateTime.now());
        entity.setRegisteredBy(requireOperator(operatorId));
        try {
            mapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该 host+port 已被登记，请勿并发覆盖主机密钥");
        }
        log.info("管理员显式登记 SSH 主机密钥：host={}, port={}, algorithm={}, fingerprint={}, operatorId={}",
                address.host(), address.port(), algorithm, fingerprint, operatorId);
        return toVO(entity);
    }

    @Override
    @Transactional
    public SshKnownHostVO update(Long id, SshKnownHostRequest request, Long operatorId) {
        validateRequest(request);
        SshKnownHost existing = requireById(id);
        Address address = SshHostKeys.address(request.getHost(), request.getPort());
        if (!existing.getHost().equals(address.host()) || existing.getPort() != address.port()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "更新请求的 host+port 必须与待轮换记录一致；变更地址请另行登记");
        }
        requireCurrentFingerprint(request.getExpectedCurrentFingerprint(), existing.getFingerprint());

        byte[] keyBlob = parsePublicKey(request, address);
        String algorithm = normalizeAlgorithm(request.getAlgorithm());
        String fingerprint = SshHostKeys.sha256(keyBlob);
        if (fingerprint.equals(existing.getFingerprint())) {
            return toVO(existing);
        }

        existing.setAlgorithm(algorithm);
        existing.setKeyBase64(Base64.getEncoder().encodeToString(keyBlob));
        existing.setFingerprint(fingerprint);
        existing.setRegisteredAt(LocalDateTime.now());
        existing.setRegisteredBy(requireOperator(operatorId));
        mapper.updateById(existing);
        log.info("管理员轮换 SSH 主机密钥：id={}, host={}, port={}, algorithm={}, fingerprint={}, operatorId={}",
                id, address.host(), address.port(), algorithm, fingerprint, operatorId);
        return toVO(existing);
    }

    @Override
    @Transactional
    public void delete(Long id, String expectedCurrentFingerprint, String reason, Long operatorId) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请填写删除主机密钥的原因");
        }
        SshKnownHost existing = requireById(id);
        requireCurrentFingerprint(expectedCurrentFingerprint, existing.getFingerprint());
        requireOperator(operatorId);
        mapper.deleteById(id);
        log.info("管理员删除 SSH 主机密钥：id={}, host={}, port={}, fingerprint={}, operatorId={}",
                id, existing.getHost(), existing.getPort(), existing.getFingerprint(), operatorId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredSshHostKey> findKey(String host, int port) {
        SshKnownHost entity = findByAddress(SshHostKeys.address(host, port));
        return Optional.ofNullable(entity).map(SshKnownHostServiceImpl::toStoredKey);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoredSshHostKey> findAllKeys() {
        return mapper.selectList(new QueryWrapper<SshKnownHost>()
                        .orderByAsc("host", "port"))
                .stream()
                .map(SshKnownHostServiceImpl::toStoredKey)
                .toList();
    }

    private SshKnownHost findByAddress(Address address) {
        return mapper.selectOne(new QueryWrapper<SshKnownHost>()
                .eq("host", address.host())
                .eq("port", address.port()));
    }

    private SshKnownHost requireById(Long id) {
        if (id == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "主机密钥记录不存在");
        }
        SshKnownHost entity = mapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "主机密钥记录不存在");
        }
        return entity;
    }

    private static byte[] parsePublicKey(SshKnownHostRequest request, Address address) {
        byte[] blob;
        try {
            blob = Base64.getDecoder().decode(request.getPublicKeyBase64());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "主机公钥不是合法 Base64");
        }
        if (blob.length == 0 || blob.length > 16384) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "主机公钥长度不合法");
        }

        String embeddedAlgorithm;
        try {
            ByteBuffer buffer = ByteBuffer.wrap(blob);
            int length = buffer.getInt();
            if (length <= 0 || length > 64 || length > buffer.remaining()) {
                throw new IllegalArgumentException("invalid algorithm length");
            }
            byte[] algorithmBytes = new byte[length];
            buffer.get(algorithmBytes);
            embeddedAlgorithm = new String(algorithmBytes, StandardCharsets.US_ASCII);
        } catch (RuntimeException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "主机公钥不是合法 SSH wire format");
        }

        String algorithm = normalizeAlgorithm(request.getAlgorithm());
        if (!algorithm.equals(embeddedAlgorithm)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "主机公钥算法与请求 algorithm 不一致：公钥=" + embeddedAlgorithm);
        }
        try {
            HostKey parsed = new HostKey(address.repositoryHost(), blob);
            if (!algorithm.equals(parsed.getType())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "不支持的主机公钥算法: " + algorithm);
            }
        } catch (JSchException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "主机公钥格式不合法: " + e.getMessage());
        }
        return blob;
    }

    private static String normalizeAlgorithm(String algorithm) {
        return algorithm == null ? "" : algorithm.trim().toLowerCase(Locale.ROOT);
    }

    private static void validateRequest(SshKnownHostRequest request) {
        if (request == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请求参数不能为空");
        }
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请填写登记或轮换原因");
        }
    }

    private static void requireCurrentFingerprint(String supplied, String current) {
        if (!SshHostKeys.isSha256Fingerprint(supplied)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "轮换或删除必须提供正确的 expectedCurrentFingerprint");
        }
        if (!current.equals(supplied)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "当前指纹不匹配，已拒绝修改主机密钥；请重新核对受信任渠道取得的指纹");
        }
    }

    private static Long requireOperator(Long operatorId) {
        if (operatorId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "无法识别操作管理员");
        }
        return operatorId;
    }

    private static StoredSshHostKey toStoredKey(SshKnownHost entity) {
        byte[] keyBlob;
        try {
            keyBlob = Base64.getDecoder().decode(entity.getKeyBase64());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApiCode.INTERNAL, "主机密钥仓库数据损坏: id=" + entity.getId());
        }
        return new StoredSshHostKey(entity.getId(), entity.getHost(), entity.getPort(),
                entity.getAlgorithm(), keyBlob, entity.getFingerprint(),
                entity.getRegisteredAt(), entity.getRegisteredBy());
    }

    private static SshKnownHostVO toVO(SshKnownHost entity) {
        SshKnownHostVO vo = new SshKnownHostVO();
        vo.setId(entity.getId());
        vo.setHost(entity.getHost());
        vo.setPort(entity.getPort());
        vo.setAlgorithm(entity.getAlgorithm());
        vo.setFingerprint(entity.getFingerprint());
        vo.setRegisteredAt(entity.getRegisteredAt());
        vo.setRegisteredBy(entity.getRegisteredBy());
        return vo;
    }
}
