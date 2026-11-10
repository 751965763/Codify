package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.CardKnowledgePoint;
import org.apache.ibatis.annotations.Mapper;

/**
 * 卡片-知识点关联 Mapper。
 */
@Mapper
public interface CardKnowledgePointMapper extends BaseMapper<CardKnowledgePoint> {
}
