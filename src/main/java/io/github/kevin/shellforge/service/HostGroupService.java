package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.HostGroupCreateRequest;
import io.github.kevin.shellforge.web.dto.HostGroupDTO;
import io.github.kevin.shellforge.web.dto.HostGroupUpdateRequest;
import java.util.List;

/** 主机分组业务服务接口。 */
public interface HostGroupService {

    /** 分组列表（客户端分页，沿用 host 模式） */
    List<HostGroupDTO> list();

    /** 分组树（嵌套 children，按 parent_id 构建） */
    List<HostGroupDTO> tree();

    /** 分组详情 */
    HostGroupDTO get(Long id);

    /** 创建分组 */
    HostGroupDTO create(HostGroupCreateRequest request);

    /** 更新分组 */
    HostGroupDTO update(Long id, HostGroupUpdateRequest request);

    /** 删除分组（含子分组或主机时禁止删除） */
    void delete(Long id);
}
