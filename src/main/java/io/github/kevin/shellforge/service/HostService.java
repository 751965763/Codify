package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.web.dto.HostCreateRequest;
import io.github.kevin.shellforge.web.dto.HostDTO;
import io.github.kevin.shellforge.web.dto.HostUpdateRequest;
import java.util.List;

/**
 * 主机业务服务接口。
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

    /** 加载主机并解密凭据，供 SSH 连接使用（明文仅存于内存）。 */
    Host loadDecrypted(Long id);
}
