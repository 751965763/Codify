package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.mapper.ChapterMapper;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.ChapterProgressRow;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.GlobalProgressRow;
import io.github.kevin.codify.service.ProgressService;
import io.github.kevin.codify.web.vo.ChapterProgressVO;
import io.github.kevin.codify.web.vo.GlobalProgressVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习进度聚合服务实现（只读聚合，不落库）。
 *
 * <p>卡片计数、分组与解锁态均由 SQL 计算；Service 只负责映射公开 VO 和百分比四舍五入。
 */
@Service
@RequiredArgsConstructor
public class ProgressServiceImpl implements ProgressService {

    private final ChapterMapper chapterMapper;

    @Override
    @Transactional(readOnly = true)
    public List<ChapterProgressVO> chapterProgress(Long userId) {
        return chapterMapper.selectChapterProgress(userId).stream()
                .map(this::toChapterProgressVO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public GlobalProgressVO globalProgress(Long userId) {
        GlobalProgressRow row = chapterMapper.selectGlobalProgress(userId);
        int totalCards = row.getTotalCards().intValue();
        int doneCards = row.getDoneCards().intValue();

        GlobalProgressVO vo = new GlobalProgressVO();
        vo.setTotalCards(totalCards);
        vo.setDoneCards(doneCards);
        vo.setPercent(percent(doneCards, totalCards));
        vo.setTotalChapters(row.getTotalChapters());
        vo.setUnlockedChapters(row.getUnlockedChapters());
        return vo;
    }

    private ChapterProgressVO toChapterProgressVO(ChapterProgressRow row) {
        int totalCards = row.getTotalCards();
        int doneCards = row.getDoneCards();

        ChapterProgressVO vo = new ChapterProgressVO();
        vo.setChapterId(row.getChapterId());
        vo.setChapterName(row.getChapterName());
        vo.setSort(row.getSort());
        vo.setTotalCards(totalCards);
        vo.setDoneCards(doneCards);
        vo.setPercent(percent(doneCards, totalCards));
        vo.setUnlocked(row.getUnlocked());
        return vo;
    }

    private int percent(int doneCards, int totalCards) {
        return totalCards == 0 ? 0 : Math.round((float) doneCards / totalCards * 100);
    }
}
