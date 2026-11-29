package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.KnowledgePoint;
import org.apache.ibatis.annotations.Mapper;

/**
 * 知识点 Mapper。
 */
@Mapper
public interface KnowledgePointMapper extends BaseMapper<KnowledgePoint> {
}
