package io.github.kevin.codify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 作业附件存储配置（codify.attachment.*）。
 *
 * <p>刻意与 {@code codify.upload.dir} 分开：图片目录被 {@code /uploads/**} 静态直出，
 * 附件目录不注册任何静态映射，只能经鉴权下载接口读取。</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.attachment")
public class AttachmentProperties {

    /** 附件根目录（相对路径按进程工作目录解析）。 */
    private String dir = "target/attachment";
}
