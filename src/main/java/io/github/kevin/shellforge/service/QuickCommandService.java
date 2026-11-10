package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.web.dto.QuickCommandCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandUpdateRequest;

/** 快速命令业务服务接口（服务端 IPage 分页）。 */
public interface QuickCommandService {

    /** 按分组 / 关键字分页查询 */
    IPage<QuickCommandDTO> page(Long groupId, String keyword, long current, long size);

    /** 创建命令 */
    QuickCommandDTO create(QuickCommandCreateRequest request);

    /** 更新命令 */
    QuickCommandDTO update(Long id, QuickCommandUpdateRequest request);

    /** 删除命令 */
    void delete(Long id);
}
