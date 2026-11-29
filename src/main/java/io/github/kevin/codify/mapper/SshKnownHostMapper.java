package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.SshKnownHost;
import org.apache.ibatis.annotations.Mapper;

/** SSH 已知主机密钥仓库。 */
@Mapper
public interface SshKnownHostMapper extends BaseMapper<SshKnownHost> {}
