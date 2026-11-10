package io.github.kevin.shellforge.config;

import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * RestTemplate 配置（V7 新增）。
 *
 * <p>为 AI 评分与 AI 配置测试连接提供 HTTP 客户端。
 * 连接超时 10s，读取超时 30s（大模型 API 响应较慢），使用 BufferingClientHttpRequestFactory
 * 确保能多次读取响应体。
 *
 * <p>零新增 Maven 依赖：RestTemplate 是 spring-web 内置组件。
 */
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(120));

        RestTemplate restTemplate = new RestTemplate(factory);
        restTemplate.setRequestFactory(new BufferingClientHttpRequestFactory(factory));
        return restTemplate;
    }
}
