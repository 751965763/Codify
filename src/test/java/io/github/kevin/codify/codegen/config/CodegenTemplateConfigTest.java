package io.github.kevin.codify.codegen.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import freemarker.template.Configuration;
import io.github.kevin.codify.codegen.service.CodeGenerator;
import java.util.Arrays;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** 验证 codegen 单 FreeMarker 引擎装配，且不注册 Thymeleaf Bean。 */
class CodegenTemplateConfigTest {

    @Test
    void codegenFreemarkerConfigIsPrimaryAndCodegenWiringHealthy() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(CodegenTemplateConfig.class);
            ctx.register(CodeGenerator.class);
            ctx.refresh();

            assertTrue(ctx.getBeanFactory().getBeanDefinition("codegenFreemarkerConfig").isPrimary(),
                    "codegenFreemarkerConfig 必须标记为 @Primary 以消除同类型注入歧义");
            assertNotNull(ctx.getBean(CodeGenerator.class), "CodeGenerator 应能被成功构造注入");
            assertEquals(1, ctx.getBeanNamesForType(Configuration.class).length,
                    "codegen 迷你上下文只应有一个 FreeMarker Configuration Bean");
            assertFalse(Arrays.stream(ctx.getBeanDefinitionNames())
                            .anyMatch(name -> name.toLowerCase(Locale.ROOT).contains("thymeleaf")),
                    "不得注册 Thymeleaf 引擎 Bean");
        }
    }
}
