package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.QuickCommandGroupCreateRequest;
import io.github.kevin.codify.web.dto.resp.QuickCommandGroupDTO;
import io.github.kevin.codify.web.dto.req.QuickCommandGroupUpdateRequest;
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
