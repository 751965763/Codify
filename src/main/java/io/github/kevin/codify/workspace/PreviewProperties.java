package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 预览域配置（codify.preview.*，FR-02-06 独立源）。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.preview")
public class PreviewProperties {

    /**
     * 预览地址模板，{namespace} 占位符。
     * <ul>
     *   <li>compose/生产：http://{namespace}.preview.localhost:8090（nginx 泛域名）</li>
     *   <li>本地 dev：http://localhost:8080/preview/{namespace}/（Spring 直发，不同端口=不同源）</li>
     * </ul>
     */
    private String urlTemplate = "http://localhost:8080/preview/{namespace}/";
}
