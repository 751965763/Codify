package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.Chapter;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.ChapterProgressRow;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.GlobalProgressRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 学习章节 Mapper。 */
@Mapper
public interface ChapterMapper extends BaseMapper<Chapter> {

    /** 一次查询全部启用章节的卡片计数与解锁态，不接受分页参数。 */
    List<ChapterProgressRow> selectChapterProgress(@Param("userId") Long userId);

    /** 在数据库汇总全局卡片进度与章节解锁数。 */
    GlobalProgressRow selectGlobalProgress(@Param("userId") Long userId);
}
