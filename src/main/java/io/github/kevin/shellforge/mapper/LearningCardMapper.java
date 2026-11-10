package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.LearningCard;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学习卡片 Mapper。
 */
@Mapper
public interface LearningCardMapper extends BaseMapper<LearningCard> {
}
