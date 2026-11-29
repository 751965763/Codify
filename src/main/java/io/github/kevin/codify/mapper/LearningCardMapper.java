package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.mapper.projection.CardKnowledgeProjection;
import io.github.kevin.codify.mapper.projection.LearningCardDetailProjection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 学习卡片 Mapper。
 */
@Mapper
public interface LearningCardMapper extends BaseMapper<LearningCard> {

    IPage<LearningCardDetailProjection> selectCardPage(IPage<LearningCardDetailProjection> page,
                                                       @Param("userId") Long userId,
                                                       @Param("knowledgePointId") Long knowledgePointId,
                                                       @Param("difficulty") String difficulty,
                                                       @Param("tag") String tag,
                                                       @Param("chapterId") Long chapterId);

    List<LearningCardDetailProjection> selectDetailsByIds(@Param("ids") List<Long> ids,
                                                          @Param("userId") Long userId);

    LearningCardDetailProjection selectDetailById(@Param("id") Long id,
                                                   @Param("userId") Long userId);

    List<CardKnowledgeProjection> selectKnowledgePointsByCardIds(@Param("ids") List<Long> ids);
}
