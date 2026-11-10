package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.ChapterConvertMapper;
import io.github.kevin.shellforge.entity.Chapter;
import io.github.kevin.shellforge.entity.LearningCard;
import io.github.kevin.shellforge.mapper.LearningCardMapper;
import io.github.kevin.shellforge.service.ChapterService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.ChapterCreateRequest;
import io.github.kevin.shellforge.web.dto.ChapterDTO;
import io.github.kevin.shellforge.web.dto.ChapterUpdateRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习章节业务服务实现（扁平有序 + CRUD，全局共享，不按用户隔离）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；差异逻辑（删除前校验关联卡片）通过钩子方法实现。
 * 列表按 {@code sort} 升序返回（即解锁/展示顺序）。
 */
@Service
@RequiredArgsConstructor
public class ChapterServiceImpl
        extends AbstractCrudService<Chapter, ChapterDTO, ChapterCreateRequest, ChapterUpdateRequest>
        implements ChapterService {

    private final LearningCardMapper learningCardMapper;
    private final ChapterConvertMapper chapterConvertMapper;

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "章节";
    }

    @Override
    protected ChapterDTO toDTO(Chapter chapter) {
        return chapterConvertMapper.toDTO(chapter);
    }

    @Override
    protected Chapter toCreateEntity(ChapterCreateRequest request) {
        Chapter chapter = chapterConvertMapper.toEntity(request);
        chapter.setCreatedBy(currentUserId());
        return chapter;
    }

    @Override
    protected void applyUpdate(ChapterUpdateRequest request, Chapter chapter) {
        chapterConvertMapper.applyUpdate(request, chapter);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeDelete(Chapter entity) {
        Long cnt = learningCardMapper.selectCount(
                new LambdaQueryWrapper<LearningCard>().eq(LearningCard::getChapterId, entity.getId()));
        if (cnt != null && cnt > 0) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR,
                    "该章节下仍有 " + cnt + " 张卡片，无法删除，请先迁移或清空");
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public List<ChapterDTO> list() {
        return baseMapper
                .selectList(new LambdaQueryWrapper<Chapter>()
                        .orderByAsc(Chapter::getSort)
                        .orderByAsc(Chapter::getId))
                .stream()
                .map(this::toDTO)
                .toList();
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景，创建人留空
        }
        return null;
    }
}
