package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.ChapterConvertMapper;
import io.github.kevin.codify.entity.Chapter;
import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.mapper.ChapterMapper;
import io.github.kevin.codify.mapper.LearningCardMapper;
import io.github.kevin.codify.service.ChapterService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.ChapterCreateRequest;
import io.github.kevin.codify.web.dto.resp.ChapterDTO;
import io.github.kevin.codify.web.dto.req.ChapterUpdateRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习章节业务服务实现（扁平有序 + CRUD，全局共享，不按用户隔离）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；差异逻辑（删除前校验关联卡片）通过钩子方法实现。
 * 列表按 {@code sort} 升序返回（即解锁/展示顺序）。
 */
@Service
public class ChapterServiceImpl
        extends AbstractCrudService<Chapter, ChapterDTO, ChapterCreateRequest, ChapterUpdateRequest>
        implements ChapterService {

    private final LearningCardMapper learningCardMapper;
    private final ChapterConvertMapper chapterConvertMapper;

    public ChapterServiceImpl(ChapterMapper mapper, LearningCardMapper learningCardMapper,
                              ChapterConvertMapper chapterConvertMapper) {
        super(mapper);
        this.learningCardMapper = learningCardMapper;
        this.chapterConvertMapper = chapterConvertMapper;
    }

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
        return toDTOList(baseMapper.selectList(new LambdaQueryWrapper<Chapter>()
                .orderByAsc(Chapter::getSort)
                .orderByAsc(Chapter::getId)));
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
