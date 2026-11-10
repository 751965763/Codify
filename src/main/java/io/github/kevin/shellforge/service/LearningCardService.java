package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.web.dto.LearningCardCreateRequest;
import io.github.kevin.shellforge.web.dto.LearningCardDTO;
import io.github.kevin.shellforge.web.dto.LearningCardUpdateRequest;

/**
 * 学习卡片业务服务接口。
 */
public interface LearningCardService {

    /**
     * 分页 + 筛选查询卡片。
     *
     * @param knowledgePointId 按知识点筛选（可空）
     * @param difficulty       按难度筛选（EASY/MEDIUM/HARD，可空）
     * @param tag              按标签模糊筛选（可空）
     * @param current          页码（从 1 开始）
     * @param size             每页大小，默认 20
     */
    IPage<LearningCardDTO> page(
            Long knowledgePointId, String difficulty, String tag, Long chapterId,
            long current, long size);

    /** 创建卡片（含关联知识点）。 */
    LearningCardDTO create(LearningCardCreateRequest request);

    /** 更新卡片（含关联知识点替换）。 */
    LearningCardDTO update(Long id, LearningCardUpdateRequest request);

    /** 删除卡片（级联清理卡片-知识点关联）。 */
    void delete(Long id);
}
