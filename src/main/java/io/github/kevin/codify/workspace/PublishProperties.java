package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 项目发布配置（codify.publish.*）。
 *
 * <p>学生点击「发布」后，服务端把工作区（优先 dist 构建产物）按 userId 复制到发布目录；
 * compose 部署下 nginx 把同一卷挂到 {@code /var/www/html/pub}，并以 {@code /publish/{userId}/} 路径只读对外提供。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.publish")
public class PublishProperties {

    /**
     * 发布产物根目录。
     * <ul>
     *   <li>compose/生产：/srv/published（app 可写，nginx 只读挂载；nginx 把同一卷挂到 /var/www/html/pub）</li>
     *   <li>本地 dev：./data/published（由 Spring 映射 /publish/**）</li>
     * </ul>
     */
    private String baseDir = "./data/published";

    /**
     * 发布访问地址模板，{userId} 为用户 ID。
     * <ul>
     *   <li>compose/生产：http://{host}:8090/publish/{userId}/</li>
     *   <li>本地 dev：http://localhost:8080/publish/{userId}/</li>
     * </ul>
     */
    private String urlTemplate = "http://localhost:8080/publish/{userId}/";
}
