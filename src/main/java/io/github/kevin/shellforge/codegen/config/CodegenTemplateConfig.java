package io.github.kevin.shellforge.codegen.config;

import freemarker.template.TemplateExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * 代码生成专用模板引擎配置（双引擎共存且互不干扰）。
 *
 * <p>两个引擎均由本配置<b>自管 Bean</b>提供，且关闭 Spring Boot 对 Thymeleaf / Freemarker
 * 的 MVC 视图解析器自动配置（{@code spring.thymeleaf.enabled=false} /
 * {@code spring.freemarker.enabled=false}），避免与应用现有 {@code templates/} 目录或其它视图冲突。
 *
 * <ul>
 *   <li>后端 Java 源码：Thymeleaf {@link SpringTemplateEngine}，{@link TemplateMode#TEXT} 纯文本模式，
 *       不对 {@code < > & "} 做 HTML 转义，保证 Java 泛型 / 注解原样输出。</li>
 *   <li>前端 Vue / SQL：Freemarker {@link freemarker.template.Configuration}，仅用于字符串渲染。</li>
 * </ul>
 *
 * <p>注意：本配置不声明 {@code @EnableWebMvc}，不注册任何 {@code ViewResolver}。
 */
@Configuration
public class CodegenTemplateConfig {

    /**
     * 后端 Java 模板引擎（Thymeleaf，TEXT 模式）。
     *
     * @return 自定义 {@link SpringTemplateEngine}，模板位于 classpath {@code /templates/codegen/}
     */
    @Bean
    public SpringTemplateEngine codegenThymeleafEngine() {
        SpringTemplateEngine engine = new SpringTemplateEngine();

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/codegen/");
        resolver.setSuffix(".ftl");
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        engine.setTemplateResolver(resolver);

        return engine;
    }

    /**
     * 前端 Vue / SQL 模板引擎（Freemarker）。
     *
     * @return Freemarker {@link Configuration}，模板位于 classpath {@code /templates/codegen}
     */
    @Bean
    @Primary
    public freemarker.template.Configuration codegenFreemarkerConfig() {
        freemarker.template.Configuration configuration = new freemarker.template.Configuration(freemarker.template.Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodegenTemplateConfig.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        return configuration;
    }
}
