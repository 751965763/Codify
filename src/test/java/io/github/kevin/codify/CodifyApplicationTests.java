package io.github.kevin.codify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 预置的 Spring Boot 冒烟测试（@SpringBootTest 加载完整应用上下文）。
 *
 * <p>用于验证整个应用上下文能够成功装配并启动（含 sshReadExecutor 线程池 Bean、
 * Sa-Token 配置、MyBatis-Plus 等）。本项目无内置 H2，需真实 MySQL（通过
 * {@code CODIFY_DB_HOST} 环境变量指定）才能跑通；未显式指定数据库主机时跳过，
 * 避免本地无数据库环境误跑，而不是永久关闭应用装配门禁。
 *
 * <p>历史上本测试曾暴露两处底层装配缺陷，均已修复：
 * ① {@code sshReadExecutor} Bean 此前声明为 {@code Executor}，而 {@code SshSessionManager}
 *    需要 {@code ExecutorService} —— 已将 {@code AsyncConfig} 改为返回
 *    {@code ExecutorService}（底层 {@code ThreadPoolExecutor}）；
 * ② datasource URL 的 {@code characterEncoding=utf8mb4} 被 MySQL Connector/J 拒绝
 *    （{@code Unsupported character encoding 'utf8mb4'}）—— 已改为 {@code UTF-8}。
 */
@EnabledIfEnvironmentVariable(named = "CODIFY_DB_HOST", matches = "\\S+")
@SpringBootTest
class CodifyApplicationTests {

    @Test
    void contextLoads() {
    }

}
