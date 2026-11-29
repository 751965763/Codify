package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.LearningCardConvertMapper;
import io.github.kevin.codify.entity.CardKnowledgePoint;
import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.mapper.CardKnowledgePointMapper;
import io.github.kevin.codify.mapper.LearningCardMapper;
import io.github.kevin.codify.mapper.LearningRecordMapper;
import io.github.kevin.codify.mapper.projection.CardKnowledgeProjection;
import io.github.kevin.codify.mapper.projection.LearningCardDetailProjection;
import io.github.kevin.codify.service.LearningCardService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.LearningCardCreateRequest;
import io.github.kevin.codify.web.dto.resp.LearningCardDTO;
import io.github.kevin.codify.web.dto.req.LearningCardUpdateRequest;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习卡片业务服务实现。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板。差异逻辑：
 * <ul>
 *   <li>卡片与知识点通过 {@code card_knowledge_point} 多对多关联，创建/更新时整体替换关联；</li>
 *   <li>要求学习时长 {@code requiredDurationSec >= 15}，编辑时不得低于该卡已有 {@code accumulatedDurationSec}；</li>
 *   <li>列表/详情 DTO 额外回填 {@code chapterName}、当前用户 {@code learningStatus} 与
 *       {@code accumulatedDurationSec}、关联知识点 id / 名称（enrichment，防 N+1）。</li>
 * </ul>
 */
@Service
public class LearningCardServiceImpl
        extends AbstractCrudService<LearningCard, LearningCardDTO,
                LearningCardCreateRequest, LearningCardUpdateRequest>
        implements LearningCardService {

    /** 要求学习时长下限（秒）。 */
    private static final int MIN_REQUIRED_DURATION = 15;

    private final CardKnowledgePointMapper cardKnowledgePointMapper;
    private final LearningRecordMapper learningRecordMapper;
    private final LearningCardConvertMapper cardConvertMapper;
    private final LearningCardMapper learningCardMapper;

    public LearningCardServiceImpl(LearningCardMapper mapper, CardKnowledgePointMapper cardKnowledgePointMapper,
                                   LearningRecordMapper learningRecordMapper,
                                   LearningCardConvertMapper cardConvertMapper) {
        super(mapper);
        this.cardKnowledgePointMapper = cardKnowledgePointMapper;
        this.learningRecordMapper = learningRecordMapper;
        this.cardConvertMapper = cardConvertMapper;
        this.learningCardMapper = mapper;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "学习卡片";
    }

    @Override
    protected LearningCardDTO toDTO(LearningCard card) {
        LearningCardDetailProjection detail = learningCardMapper.selectDetailById(
                card.getId(), currentUserId());
        LearningCardDTO dto = detail == null
                ? cardConvertMapper.toDTO(card) : cardConvertMapper.toDTO(detail);
        fillKnowledgePoints(List.of(dto));
        return dto;
    }

    @Override
    protected LearningCard toCreateEntity(LearningCardCreateRequest request) {
        LearningCard card = cardConvertMapper.toEntity(request);
        card.setStatus(1);
        card.setCreatedBy(currentUserId());
        return card;
    }

    @Override
    protected void applyUpdate(LearningCardUpdateRequest request, LearningCard card) {
        cardConvertMapper.applyUpdate(request, card);
        // 创建时 request.knowledgePointIds 已建关联；此处仅当请求显式携带时整体替换
        if (request.getKnowledgePointIds() != null) {
            replaceKnowledgePoints(card.getId(), request.getKnowledgePointIds());
        }
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(LearningCardCreateRequest request) {
        if (request.getRequiredDurationSec() == null
                || request.getRequiredDurationSec() < MIN_REQUIRED_DURATION) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR, "要求学习时长(requiredDurationSec)需 >= 15 秒");
        }
    }

    @Override
    protected void beforeUpdate(LearningCardUpdateRequest request, LearningCard entity) {
        if (request.getRequiredDurationSec() != null) {
            int required = request.getRequiredDurationSec();
            if (required < MIN_REQUIRED_DURATION) {
                throw new BusinessException(
                        ApiCode.VALIDATION_ERROR, "要求学习时长(requiredDurationSec)需 >= 15 秒");
            }
            // 编辑时：要求时长不得低于该卡已有累计学习时长（取各用户记录最大值，防已学完卡片被调低）
            int maxAccumulated = maxAccumulatedDurationSec(entity.getId());
            if (required < maxAccumulated) {
                throw new BusinessException(
                        ApiCode.VALIDATION_ERROR,
                        "要求学习时长不得低于该卡片已有累计学习时长(" + maxAccumulated + "秒)");
            }
        }
    }

    @Override
    protected void beforeDelete(LearningCard entity) {
        cardKnowledgePointMapper.delete(new LambdaQueryWrapper<CardKnowledgePoint>()
                .eq(CardKnowledgePoint::getCardId, entity.getId()));
    }

    /**
     * 批量回填章节名称、当前用户学习状态和知识点，固定使用批量查询避免分页 N+1。
     */
    @Override
    protected List<LearningCardDTO> toDTOList(List<LearningCard> cards) {
        if (cards == null || cards.isEmpty()) {
            return List.of();
        }
        List<Long> cardIds = cards.stream().map(LearningCard::getId).toList();
        Map<Long, LearningCardDetailProjection> details = learningCardMapper
                .selectDetailsByIds(cardIds, currentUserId()).stream()
                .collect(Collectors.toMap(LearningCardDetailProjection::id, detail -> detail));
        List<LearningCardDTO> dtos = cards.stream().map(card -> {
            LearningCardDetailProjection detail = details.get(card.getId());
            return detail == null ? cardConvertMapper.toDTO(card) : cardConvertMapper.toDTO(detail);
        }).toList();
        fillKnowledgePoints(dtos);
        return dtos;
    }

    // ==================== 接口特有方法 ====================

    /**
     * 覆写 create：基类 afterCreate 拿不到 request，故在插入后按 knowledgePointIds 建立关联。
     * 其余流程（beforeCreate 校验、toCreateEntity、审计填充、afterCreate）沿用基类语义。
     */
    @Override
    @Transactional
    public LearningCardDTO create(LearningCardCreateRequest request) {
        beforeCreate(request);
        LearningCard entity = toCreateEntity(request);
        fillAuditOnCreate(entity);   // 基类 protected，可直接用
        baseMapper.insert(entity);
        replaceKnowledgePoints(entity.getId(), request.getKnowledgePointIds());
        afterCreate(entity);
        return toDTO(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<LearningCardDTO> page(
            Long knowledgePointId, String difficulty, String tag, Long chapterId,
            long current, long size) {
        long pageCurrent = Math.max(1, current);
        long pageSize = Math.max(1, Math.min(size, 100));
        IPage<LearningCardDetailProjection> page = learningCardMapper.selectCardPage(
                new Page<>(pageCurrent, pageSize), currentUserId(), knowledgePointId,
                difficulty, tag, chapterId);
        List<LearningCardDTO> records = page.getRecords().stream()
                .map(cardConvertMapper::toDTO).toList();
        fillKnowledgePoints(records);
        Page<LearningCardDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(records);
        return PageResult.of(result);
    }

    // ==================== 私有方法 ====================

    /** 取某卡片所有学习记录中累计时长的最大值（无记录返回 0）。 */
    private int maxAccumulatedDurationSec(Long cardId) {
        Integer maximum = learningRecordMapper.selectMaxAccumulatedDurationSec(cardId);
        return maximum == null ? 0 : maximum;
    }

    private void fillKnowledgePoints(List<LearningCardDTO> dtos) {
        if (dtos.isEmpty()) {
            return;
        }
        List<Long> cardIds = dtos.stream().map(LearningCardDTO::getId).toList();
        Map<Long, List<CardKnowledgeProjection>> pointsByCard = learningCardMapper
                .selectKnowledgePointsByCardIds(cardIds).stream()
                .collect(Collectors.groupingBy(CardKnowledgeProjection::cardId));
        for (LearningCardDTO dto : dtos) {
            List<CardKnowledgeProjection> points = pointsByCard.getOrDefault(dto.getId(), List.of());
            dto.setKnowledgePointIds(points.stream().map(CardKnowledgeProjection::knowledgePointId)
                    .filter(Objects::nonNull).distinct().toList());
            dto.setKnowledgePointNames(points.stream().map(CardKnowledgeProjection::knowledgePointName)
                    .filter(Objects::nonNull).distinct().toList());
        }
    }

    private void replaceKnowledgePoints(Long cardId, List<Long> knowledgePointIds) {
        cardKnowledgePointMapper.delete(new LambdaQueryWrapper<CardKnowledgePoint>()
                .eq(CardKnowledgePoint::getCardId, cardId));
        if (knowledgePointIds != null) {
            for (Long kpId : knowledgePointIds) {
                CardKnowledgePoint link = new CardKnowledgePoint();
                link.setCardId(cardId);
                link.setKnowledgePointId(kpId);
                cardKnowledgePointMapper.insert(link);
            }
        }
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景（如种子数据），创建人留空
        }
        return null;
    }
}
