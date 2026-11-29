package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.SysRefreshToken;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 刷新令牌 Mapper。 */
@Mapper
public interface SysRefreshTokenMapper extends BaseMapper<SysRefreshToken> {

    /**
     * 原子消费一个仍有效且未撤销的刷新令牌。
     *
     * @return 更新行数；并发重放时只有一个请求能返回 1
     */
    int consumeIfActive(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);
}
