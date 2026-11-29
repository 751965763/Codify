package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.ChapterCreateRequest;
import io.github.kevin.codify.web.dto.resp.ChapterDTO;
import io.github.kevin.codify.web.dto.req.ChapterUpdateRequest;
import java.util.List;

/** 学习章节业务服务接口。 */
public interface ChapterService {

    /** 章节列表（按 sort 升序）。 */
    List<ChapterDTO> list();

    /** 创建章节。 */
    ChapterDTO create(ChapterCreateRequest request);

    /** 更新章节。 */
    ChapterDTO update(Long id, ChapterUpdateRequest request);

    /** 删除章节（含卡片时禁止删除）。 */
    void delete(Long id);
}
