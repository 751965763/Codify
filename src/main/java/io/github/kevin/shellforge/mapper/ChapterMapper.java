package io.github.kevin.shellforge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.entity.Chapter;
import org.apache.ibatis.annotations.Mapper;

/** 学习章节 Mapper。 */
@Mapper
public interface ChapterMapper extends BaseMapper<Chapter> {}
