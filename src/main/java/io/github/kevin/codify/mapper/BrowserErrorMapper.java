package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.BrowserError;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 浏览器错误 Mapper。 */
@Mapper
public interface BrowserErrorMapper extends BaseMapper<BrowserError> {

    /** 查询工作区最近 30 分钟的浏览器错误。 */
    List<BrowserError> selectRecent(@Param("workspaceId") Long workspaceId,
                                    @Param("capturedAfter") LocalDateTime capturedAfter,
                                    @Param("limit") int limit);
}
