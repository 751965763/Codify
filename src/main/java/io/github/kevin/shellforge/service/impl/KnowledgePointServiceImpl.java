package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.converter.KnowledgePointConvertMapper;
import io.github.kevin.shellforge.entity.CardKnowledgePoint;
import io.github.kevin.shellforge.entity.KnowledgePoint;
import io.github.kevin.shellforge.mapper.CardKnowledgePointMapper;
import io.github.kevin.shellforge.service.KnowledgePointService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.KnowledgePointCreateRequest;
import io.github.kevin.shellforge.web.dto.KnowledgePointDTO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 知识点业务服务实现（U == C，更新请求复用创建请求）。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；删除前级联清理 {@code card_knowledge_point}
 * 关联表（保留 {@code CardKnowledgePointMapper}）。无唯一性校验（与既有实现保持一致）。
 */
@Service
@RequiredArgsConstructor
public class KnowledgePointServiceImpl
        extends AbstractCrudService<KnowledgePoint, KnowledgePointDTO, KnowledgePointCreateRequest, KnowledgePointCreateRequest>
        implements KnowledgePointService {

    /** 卡片-知识点关联 Mapper，用于删除前级联清理。 */
    private final CardKnowledgePointMapper cardKnowledgePointMapper;
    private final KnowledgePointConvertMapper kpConvertMapper;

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
    public IPage<KnowledgePointDTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<KnowledgePoint> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(KnowledgePoint::getName, keyword)
                    .or()
                    .like(KnowledgePoint::getCategory, keyword));
        }
        wrapper.orderByDesc(KnowledgePoint::getId);

        IPage<KnowledgePoint> page = baseMapper.selectPage(new Page<>(current, size), wrapper);
        List<KnowledgePointDTO> dtoList = page.getRecords().stream()
                .map(kpConvertMapper::toDTO)
                .toList();

        IPage<KnowledgePointDTO> result = new Page<>(current, size, page.getTotal());
        result.setRecords(dtoList);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<KnowledgePointDTO> list() {
        return baseMapper.selectList(
                        new LambdaQueryWrapper<KnowledgePoint>().orderByDesc(KnowledgePoint::getId))
                .stream()
                .map(kpConvertMapper::toDTO)
                .toList();
    }
}
