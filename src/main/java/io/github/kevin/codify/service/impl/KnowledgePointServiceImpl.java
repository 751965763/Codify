package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.converter.KnowledgePointConvertMapper;
import io.github.kevin.codify.entity.CardKnowledgePoint;
import io.github.kevin.codify.entity.KnowledgePoint;
import io.github.kevin.codify.mapper.CardKnowledgePointMapper;
import io.github.kevin.codify.mapper.KnowledgePointMapper;
import io.github.kevin.codify.service.KnowledgePointService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.KnowledgePointCreateRequest;
import io.github.kevin.codify.web.dto.resp.KnowledgePointDTO;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 知识点业务服务实现（U == C，更新请求复用创建请求）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；删除前级联清理 {@code card_knowledge_point}
 * 关联表（保留 {@code CardKnowledgePointMapper}）。无唯一性校验（与既有实现保持一致）。
 */
@Service
public class KnowledgePointServiceImpl
        extends AbstractCrudService<KnowledgePoint, KnowledgePointDTO, KnowledgePointCreateRequest, KnowledgePointCreateRequest>
        implements KnowledgePointService {

    /** 卡片-知识点关联 Mapper，用于删除前级联清理。 */
    private final CardKnowledgePointMapper cardKnowledgePointMapper;
    private final KnowledgePointConvertMapper kpConvertMapper;

    public KnowledgePointServiceImpl(KnowledgePointMapper mapper,
                                     CardKnowledgePointMapper cardKnowledgePointMapper,
                                     KnowledgePointConvertMapper kpConvertMapper) {
        super(mapper);
        this.cardKnowledgePointMapper = cardKnowledgePointMapper;
        this.kpConvertMapper = kpConvertMapper;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "知识点";
    }

    @Override
    protected KnowledgePointDTO toDTO(KnowledgePoint point) {
        return kpConvertMapper.toDTO(point);
    }

    @Override
    protected KnowledgePoint toCreateEntity(KnowledgePointCreateRequest request) {
        return kpConvertMapper.toEntity(request);
    }

    @Override
    protected void applyUpdate(KnowledgePointCreateRequest request, KnowledgePoint point) {
        kpConvertMapper.applyUpdate(request, point);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeDelete(KnowledgePoint point) {
        cardKnowledgePointMapper.delete(
                new LambdaQueryWrapper<CardKnowledgePoint>()
                        .eq(CardKnowledgePoint::getKnowledgePointId, point.getId()));
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public PageResult<KnowledgePointDTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<KnowledgePoint> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(KnowledgePoint::getName, keyword)
                    .or()
                    .like(KnowledgePoint::getCategory, keyword));
        }
        wrapper.orderByDesc(KnowledgePoint::getId);

        IPage<KnowledgePoint> page = page(current, size, wrapper);
        return PageResult.of(page.convert(kpConvertMapper::toDTO));
    }

    @Override
    @Transactional(readOnly = true)
    public List<KnowledgePointDTO> list() {
        return toDTOList(baseMapper.selectList(
                new LambdaQueryWrapper<KnowledgePoint>().orderByDesc(KnowledgePoint::getId)));
    }
}
