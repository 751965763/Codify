package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.KnowledgePointCreateRequest;
import io.github.kevin.codify.web.dto.resp.KnowledgePointDTO;

/**
 * 知识点业务服务接口。
 */
public interface KnowledgePointService {

    /** 分页查询知识点（按名称/分类关键字搜索）。 */
    PageResult<KnowledgePointDTO> page(String keyword, long current, long size);

    /** 全部知识点列表（卡片关联选择用）。 */
    java.util.List<KnowledgePointDTO> list();

    /** 创建知识点。 */
    KnowledgePointDTO create(KnowledgePointCreateRequest request);

    /** 更新知识点。 */
    KnowledgePointDTO update(Long id, KnowledgePointCreateRequest request);

    /** 删除知识点（级联清理卡片-知识点关联）。 */
    void delete(Long id);
}
