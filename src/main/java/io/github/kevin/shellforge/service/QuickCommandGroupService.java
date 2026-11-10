package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.QuickCommandGroupCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupUpdateRequest;
import java.util.List;

/** 快速命令分组业务服务接口。 */
public interface QuickCommandGroupService {

    /** 分组列表（客户端分页，沿用 host 模式） */
    List<QuickCommandGroupDTO> list();

    /** 分组详情 */
    QuickCommandGroupDTO get(Long id);

    /** 创建分组 */
    QuickCommandGroupDTO create(QuickCommandGroupCreateRequest request);

    /** 更新分组 */
    QuickCommandGroupDTO update(Long id, QuickCommandGroupUpdateRequest request);

    /** 删除分组（含命令时禁止删除） */
    void delete(Long id);
}
