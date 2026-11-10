package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.vo.ChapterProgressVO;
import io.github.kevin.shellforge.web.vo.GlobalProgressVO;
import java.util.List;

/**
 * 学习进度聚合服务接口（只读聚合，不落库）。
 */
public interface ProgressService {

    /** 全局进度：全量已启用卡片的完成度 + 已解锁章节数。 */
    GlobalProgressVO globalProgress(Long userId);

    /** 章节维度进度：每章完成度 + 派生解锁态（按 sort 升序）。 */
    List<ChapterProgressVO> chapterProgress(Long userId);
}
