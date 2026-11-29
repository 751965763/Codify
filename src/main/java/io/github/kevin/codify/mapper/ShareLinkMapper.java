package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.ShareLink;
import org.apache.ibatis.annotations.Mapper;

/** ShareLink Mapper。 */
@Mapper
public interface ShareLinkMapper extends BaseMapper<ShareLink> {

    long sumViewCount();
}
