package io.github.kevin.codify.codegen.config;

import freemarker.template.TemplateExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 代码生成专用 FreeMarker 配置。
 *
 * <p>全部 13 个模板统一由 FreeMarker 以纯文本方式渲染，不注册 MVC 视图解析器，
 * 也不创建 Thymeleaf 引擎。{@code @Primary} 用于避免与 Boot 自动配置中的
 * FreeMarker {@link Configuration} Bean 发生构造注入歧义。
 */
@Configuration
public class CodegenTemplateConfig {

    @Bean
    @Primary
    public freemarker.template.Configuration codegenFreemarkerConfig() {
        freemarker.template.Configuration configuration =
                new freemarker.template.Configuration(freemarker.template.Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodegenTemplateConfig.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        return configuration;
    }
}
