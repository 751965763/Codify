package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.QuickCommandCreateRequest;
import io.github.kevin.codify.web.dto.resp.QuickCommandDTO;
import io.github.kevin.codify.web.dto.req.QuickCommandUpdateRequest;

/** 快速命令业务服务接口（公共分页契约为 PageResult）。 */
public interface QuickCommandService {

    /** 按分组 / 关键字分页查询 */
    PageResult<QuickCommandDTO> page(Long groupId, String keyword, long current, long size);

    /** 创建命令 */
    QuickCommandDTO create(QuickCommandCreateRequest request);

    /** 更新命令 */
    QuickCommandDTO update(Long id, QuickCommandUpdateRequest request);

    /** 删除命令 */
    void delete(Long id);
}
