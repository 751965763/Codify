package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.PracticeCommand;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 练习命令 Mapper。
 */
@Mapper
public interface PracticeCommandMapper extends BaseMapper<PracticeCommand> {

    /** 在写事务内锁定会话行，串行化同一会话的命令序号分配。 */
    int lockById(@Param("sessionId") Long sessionId);

    /** 取当前会话已用命令序号的最大值加一；空会话从 1 开始。 */
    int nextSequence(@Param("sessionId") Long sessionId);
}
