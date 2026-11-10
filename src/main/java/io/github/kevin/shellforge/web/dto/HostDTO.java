package io.github.kevin.shellforge.web.dto;

import io.github.kevin.shellforge.entity.AuthType;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 主机数据传输对象（对外暴露，绝不返回任何密钥字段）。
 */
@Getter
@Setter
public class HostDTO {

    private Long id;
    private String name;
    private String ip;
    private int port;
    private String username;
    private AuthType authType;
    private boolean enabled;
    private Long groupId;
    private Long userId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
