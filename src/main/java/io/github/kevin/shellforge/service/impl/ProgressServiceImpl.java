package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.shellforge.common.enums.LearningStatus;
import io.github.kevin.shellforge.entity.Chapter;
import io.github.kevin.shellforge.entity.LearningCard;
import io.github.kevin.shellforge.entity.LearningRecord;
import io.github.kevin.shellforge.mapper.ChapterMapper;
import io.github.kevin.shellforge.mapper.LearningCardMapper;
import io.github.kevin.shellforge.mapper.LearningRecordMapper;
import io.github.kevin.shellforge.service.ProgressService;
import io.github.kevin.shellforge.web.vo.ChapterProgressVO;
import io.github.kevin.shellforge.web.vo.GlobalProgressVO;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习进度聚合服务实现（只读聚合，不落库）。
 *
 * <p>解锁态为读取时派生：第 1 章恒解锁；第 N 章解锁 ⟺ 第 N-1 章存在卡片
 * 且全部卡片均已有 DONE 学习记录（个人维度，按当前 userId 统计）。
 */
@Service
@RequiredArgsConstructor
public class ProgressServiceImpl implements ProgressService {

    private final ChapterMapper chapterMapper;
    private final LearningCardMapper learningCardMapper;
    private final LearningRecordMapper learningRecordMapper;

    @Override
    @Transactional(readOnly = true)
    public List<ChapterProgressVO> chapterProgress(Long userId) {
        List<Chapter> chapters = chapterMapper.selectList(
                new QueryWrapper<Chapter>().eq("status", 1).orderByAsc("sort").orderByAsc("id"));

        List<ChapterProgressVO> result = new ArrayList<>(chapters.size());
        for (Chapter chapter : chapters) {
            List<Long> cardIds = learningCardMapper
                    .selectList(new QueryWrapper<LearningCard>()
                            .eq("chapter_id", chapter.getId())
                            .eq("status", 1))
                    .stream()
                    .map(LearningCard::getId)
                    .toList();

            int totalCards = cardIds.size();
            int doneCards = countDone(userId, cardIds);
            int percent = totalCards == 0 ? 0 : Math.round((float) doneCards / totalCards * 100);

            ChapterProgressVO vo = new ChapterProgressVO();
            vo.setChapterId(chapter.getId());
            vo.setChapterName(chapter.getName());
            vo.setSort(chapter.getSort());
            vo.setTotalCards(totalCards);
            vo.setDoneCards(doneCards);
            vo.setPercent(percent);
            result.add(vo);
        }

        // 解锁判定（按 sort 顺序派生）
        for (int i = 0; i < result.size(); i++) {
            if (i == 0) {
                result.get(i).setUnlocked(true);
            } else {
                ChapterProgressVO prev = result.get(i - 1);
                boolean unlocked =
                        prev.getTotalCards() != null
                                && prev.getTotalCards() > 0
                                && prev.getTotalCards().equals(prev.getDoneCards());
                result.get(i).setUnlocked(unlocked);
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public GlobalProgressVO globalProgress(Long userId) {
        List<ChapterProgressVO> chapters = chapterProgress(userId);

        int totalChapters = chapters.size();
        int unlockedChapters =
                (int) chapters.stream().filter(ChapterProgressVO::getUnlocked).count();

        long totalCards =
                learningCardMapper.selectCount(new QueryWrapper<LearningCard>().eq("status", 1));
        int doneCards;
        if (totalCards == 0) {
            doneCards = 0;
        } else {
            List<Long> cardIds = learningCardMapper
                    .selectList(new QueryWrapper<LearningCard>().eq("status", 1))
                    .stream()
                    .map(LearningCard::getId)
                    .toList();
            doneCards = countDone(userId, cardIds);
        }
        int percent = totalCards == 0 ? 0 : Math.round((float) doneCards / (int) totalCards * 100);

        GlobalProgressVO vo = new GlobalProgressVO();
        vo.setTotalCards((int) totalCards);
        vo.setDoneCards(doneCards);
        vo.setPercent(percent);
        vo.setTotalChapters(totalChapters);
        vo.setUnlockedChapters(unlockedChapters);
        return vo;
    }

    /** 统计 userId 在给定卡片集合内已 DONE 的卡片数（空集合或 userId 为空返回 0）。 */
    private int countDone(Long userId, List<Long> cardIds) {
        if (userId == null || cardIds == null || cardIds.isEmpty()) {
            return 0;
        }
        Long count = learningRecordMapper.selectCount(new QueryWrapper<LearningRecord>()
                .eq("user_id", userId)
                .eq("status", LearningStatus.DONE.getValue())
                .in("card_id", cardIds));
        return count == null ? 0 : count.intValue();
    }
}
