package io.github.kevin.shellforge;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 预置的 Spring Boot 冒烟测试（@SpringBootTest 加载完整应用上下文）。
 *
 * <p>用于验证整个应用上下文能够成功装配并启动（含 sshReadExecutor 线程池 Bean、
 * Sa-Token 配置、MyBatis-Plus 等）。本项目无内置 H2，需真实 MySQL（通过
 * {@code SHELLFORGE_DB_*} 环境变量指定）才能跑通；CI/沙箱环境无 MySQL，故默认禁用。
 *
 * <p>历史上本测试曾暴露两处底层装配缺陷，均已修复：
 * ① {@code sshReadExecutor} Bean 此前声明为 {@code Executor}，而 {@code SshSessionManager}
 *    需要 {@code ExecutorService} —— 已将 {@code AsyncConfig} 改为返回
 *    {@code ExecutorService}（底层 {@code ThreadPoolExecutor}）；
 * ② datasource URL 的 {@code characterEncoding=utf8mb4} 被 MySQL Connector/J 拒绝
 *    （{@code Unsupported character encoding 'utf8mb4'}）—— 已改为 {@code UTF-8}。
 * 在具备可达 MySQL 的环境中取消 {@code @Disabled} 即可使本测试通过。
 */
@Disabled("需真实 MySQL（本项目无 H2）；底层缺陷已修复，具备 SHELLFORGE_DB_* 环境时启用")
@SpringBootTest
class ShellForgeApplicationTests {

    @Test
    void contextLoads() {
    }

}
