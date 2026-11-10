package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.LearningCardConvertMapper;
import io.github.kevin.shellforge.entity.CardKnowledgePoint;
import io.github.kevin.shellforge.entity.Chapter;
import io.github.kevin.shellforge.entity.KnowledgePoint;
import io.github.kevin.shellforge.entity.LearningCard;
import io.github.kevin.shellforge.entity.LearningRecord;
import io.github.kevin.shellforge.mapper.CardKnowledgePointMapper;
import io.github.kevin.shellforge.mapper.ChapterMapper;
import io.github.kevin.shellforge.mapper.KnowledgePointMapper;
import io.github.kevin.shellforge.mapper.LearningRecordMapper;
import io.github.kevin.shellforge.service.LearningCardService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.LearningCardCreateRequest;
import io.github.kevin.shellforge.web.dto.LearningCardDTO;
import io.github.kevin.shellforge.web.dto.LearningCardUpdateRequest;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class LearningCardServiceImpl
        extends AbstractCrudService<LearningCard, LearningCardDTO,
                LearningCardCreateRequest, LearningCardUpdateRequest>
        implements LearningCardService {

    /** 要求学习时长下限（秒）。 */
    private static final int MIN_REQUIRED_DURATION = 15;

    private final CardKnowledgePointMapper cardKnowledgePointMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final ChapterMapper chapterMapper;
    private final LearningRecordMapper learningRecordMapper;
    private final LearningCardConvertMapper cardConvertMapper;

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "学习卡片";
    }

    @Override
    protected LearningCardDTO toDTO(LearningCard card) {
        LearningCardDTO dto = cardConvertMapper.toDTO(card);

        // 章节名称
        if (card.getChapterId() != null) {
            Chapter chapter = chapterMapper.selectById(card.getChapterId());
            dto.setChapterName(chapter != null ? chapter.getName() : null);
        }

        // 当前登录用户的学习状态与累计时长
        Long userId = currentUserId();
        if (userId != null) {
            LearningRecord record = learningRecordMapper.selectOne(new LambdaQueryWrapper<LearningRecord>()
                    .eq(LearningRecord::getUserId, userId)
                    .eq(LearningRecord::getCardId, card.getId()));
            if (record != null) {
                dto.setLearningStatus(record.getStatus());
                dto.setAccumulatedDurationSec(record.getAccumulatedDurationSec());
            }
        }

        // 关联知识点 id 列表 + 名称列表
        List<CardKnowledgePoint> links = cardKnowledgePointMapper
                .selectList(new LambdaQueryWrapper<CardKnowledgePoint>()
                        .eq(CardKnowledgePoint::getCardId, card.getId()));
        List<Long> kpIds = links.stream().map(CardKnowledgePoint::getKnowledgePointId).toList();
        dto.setKnowledgePointIds(kpIds);
        if (!kpIds.isEmpty()) {
            List<String> names = knowledgePointMapper.selectBatchIds(kpIds).stream()
                    .map(KnowledgePoint::getName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            dto.setKnowledgePointNames(names);
        }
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
    public IPage<LearningCardDTO> page(
            Long knowledgePointId, String difficulty, String tag, Long chapterId,
            long current, long size) {
        LambdaQueryWrapper<LearningCard> wrapper = new LambdaQueryWrapper<>();
        if (knowledgePointId != null) {
            List<Long> cardIds = cardKnowledgePointMapper
                    .selectList(new LambdaQueryWrapper<CardKnowledgePoint>()
                            .eq(CardKnowledgePoint::getKnowledgePointId, knowledgePointId))
                    .stream()
                    .map(CardKnowledgePoint::getCardId)
                    .toList();
            if (cardIds.isEmpty()) {
                return new Page<LearningCardDTO>(current, size).setRecords(List.of());
            }
            wrapper.in(LearningCard::getId, cardIds);
        }
        if (difficulty != null && !difficulty.isBlank()) {
            wrapper.eq(LearningCard::getDifficulty, difficulty);
        }
        if (tag != null && !tag.isBlank()) {
            wrapper.like(LearningCard::getTags, tag);
        }
        if (chapterId != null) {
            wrapper.eq(LearningCard::getChapterId, chapterId);
        }
        wrapper.eq(LearningCard::getStatus, 1).orderByDesc(LearningCard::getId);
        IPage<LearningCard> page = baseMapper.selectPage(new Page<>(current, size), wrapper);
        return page.convert(this::toDTO);
    }

    // ==================== 私有方法 ====================

    /** 取某卡片所有学习记录中累计时长的最大值（无记录返回 0）。 */
    private int maxAccumulatedDurationSec(Long cardId) {
        List<LearningRecord> records =
                learningRecordMapper.selectList(new LambdaQueryWrapper<LearningRecord>()
                        .eq(LearningRecord::getCardId, cardId));
        return records.stream()
                .mapToInt(r -> r.getAccumulatedDurationSec() == null ? 0 : r.getAccumulatedDurationSec())
                .max()
                .orElse(0);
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
