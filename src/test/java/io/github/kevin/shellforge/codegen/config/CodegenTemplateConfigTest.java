package io.github.kevin.shellforge.codegen.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import freemarker.template.Configuration;
import io.github.kevin.shellforge.codegen.config.CodegenTemplateConfig;
import io.github.kevin.shellforge.codegen.service.CodeGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * 针对「两个同类型 freemarker.template.Configuration Bean 导致构造注入歧义」BugFix 的沙箱回归测试。
 *
 * <p>设计要点（沙箱局限性说明）：
 * <ul>
 *   <li>本测试不引入 spring-test / 不触发组件扫描，仅用 {@link AnnotationConfigApplicationContext}
 *       显式注册 {@link CodegenTemplateConfig} 与 {@link CodeGenerator} 两个类，避免拉起需要 MySQL 的
 *       其它 Bean（沙箱无 MySQL，无法启动完整 Boot 上下文）。</li>
 *   <li>迷你上下文中只存在我们自管的 {@code codegenFreemarkerConfig}（不存在 Boot 自动配置的
 *       {@code freeMarkerConfiguration}），因此本测试<b>不能复现</b>「两个 Bean 同时存在」的歧义场景——
 *       那一场景的最终确认必须在用户 Docker 部署环境（{@code docker compose up -d --build}）完成。</li>
 *   <li>本测试验证两件事：(a) {@code @Primary} 修复标志确实写到了 Bean 定义上；(b) 代码生成模块的
 *       Bean 装配健康——正是生产环境失败的那一处（{@code CodeGenerator} 的构造注入）能成功。</li>
 * </ul>
 */
class CodegenTemplateConfigTest {

    @Test
    void codegenFreemarkerConfigIsPrimaryAndCodegenWiringHealthy() {
        // 迷你 Spring 上下文：只装本模块相关 Bean，不触发组件扫描（避免引入需要 DB 的其它 Bean）
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        ctx.register(CodegenTemplateConfig.class);
        ctx.register(CodeGenerator.class);   // 显式注册，不触发组件扫描
        ctx.refresh();

        // (a) 修复标志落地：@Primary 已写到 codegenFreemarkerConfig 的 Bean 定义上
        assertTrue(
                ctx.getBeanFactory().getBeanDefinition("codegenFreemarkerConfig").isPrimary(),
                "codegenFreemarkerConfig 必须标记为 @Primary 以消除同类型注入歧义");

        // (b) 代码生成模块装配健康：CodeGenerator 的构造注入（生产环境失败的那一处）能成功
        assertNotNull(ctx.getBean(CodeGenerator.class), "CodeGenerator 应能被成功构造注入");
        assertNotNull(ctx.getBean(Configuration.class), "freemarker.template.Configuration Bean 应存在");
        assertNotNull(ctx.getBean(SpringTemplateEngine.class), "SpringTemplateEngine Bean 应存在");

        ctx.close();
    }
}
