package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.HostCreateRequest;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.dto.req.HostUpdateRequest;
import java.util.List;

/**
 * 主机业务服务接口。
 *
 * <p>解密凭据与主机实体仅用于连接内部能力，见 {@code service.internal.HostServiceInternal}。
 */
public interface HostService {

    /** 主机列表（返回全部）。 */
    List<HostDTO> list();

    /** 主机列表（按分组过滤；groupId 为空返回全部）。 */
    List<HostDTO> list(Long groupId);

    /** 主机详情（不含密钥） */
    HostDTO get(Long id);

    /** 创建主机（凭据加密存储） */
    HostDTO create(HostCreateRequest request);

    /** 更新主机（部分更新，凭据按需加密） */
    HostDTO update(Long id, HostUpdateRequest request);

    /** 删除主机 */
    void delete(Long id);
}
