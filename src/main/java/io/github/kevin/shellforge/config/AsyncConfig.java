package io.github.kevin.shellforge.config;

import java.util.concurrent.ExecutorService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 异步线程池配置。
 *
 * <p>提供两个线程池：
 * <ul>
 *   <li>{@code sshReadExecutor}：专用于 SSH 通道的输出读取线程，避免阻塞 Web 请求线程。</li>
 *   <li>{@code logExecutor}：专用于操作日志异步写入（V6 新增），核心 2 线程 / 最大 4 线程 /
 *       有界队列 500 / CallerRunsPolicy 兜底。</li>
 * </ul>
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "sshReadExecutor")
    public ExecutorService sshReadExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(50);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ssh-read-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor.getThreadPoolExecutor();
    }

    /**
     * 操作日志异步写入线程池（V6 新增）。
     *
     * <p>core=2, max=4, queue=500, CallerRunsPolicy。
     * 线程池满或 DB 异常时仅打 error 日志，不阻塞业务接口返回。
     */
    @Bean(name = "logExecutor")
    public ExecutorService logExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("op-log-");
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor.getThreadPoolExecutor();
    }
}
