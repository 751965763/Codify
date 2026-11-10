package io.github.kevin.shellforge.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 异步线程池配置。
 *
 * <p>提供两个执行器：
 * <ul>
 *   <li>{@code sshReadExecutor}：专用于 SSH 通道的输出读取，避免阻塞 Web 请求线程。
 *       <b>使用虚拟线程（每任务一虚拟线程，无池上限、无排队）</b>——每个终端对应一个常驻阻塞式
 *       读循环（阻塞在 {@code InputStream.read} 上，直到终端关闭才退出），数量随在线终端线性增长，
 *       不能用有界平台线程池承载。</li>
 *   <li>{@code logExecutor}：专用于操作日志异步写入（V6 新增），核心 2 线程 / 最大 4 线程 /
 *       有界队列 500 / CallerRunsPolicy 兜底。</li>
 * </ul>
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * SSH 输出读取执行器：每个终端一个虚拟线程。
     *
     * <p>此处<strong>必须</strong>使用虚拟线程而非 {@code ThreadPoolTaskExecutor}：
     * {@code ThreadPoolExecutor} 的扩容策略是“先填满队列再扩线程”，当 core=4、queue=100 时，
     * 第 5~104 个终端的读任务会滞留在队列中而读线程根本不启动，于是 SSH 已连上、
     * {@code connected} 状态已下发，但远端输出永远不回写 WebSocket
     * （前端表现为“已连接但没有返回”）。
     * {@link Executors#newVirtualThreadPerTaskExecutor()} 为每个任务直接分配一个虚拟线程，
     * 提交即执行，不排队、不扩容、不拒绝。
     *
     * <p>返回类型保持 {@link ExecutorService}，与 {@code SshSessionManager} 的构造器注入签名一致。
     *
     * <p>显式指定 {@code destroyMethod = "shutdown"}：JDK 的虚拟线程执行器（
     * {@code ThreadPerTaskExecutor}）实现了 {@link AutoCloseable}，其 {@code close()} 会
     * 一直阻塞等待全部任务终止；而读循环是常驻阻塞任务，若沿用 Spring 的 destroy 推断
     * （调用 {@code close()}）会导致容器关闭时挂起。{@code shutdown()} 非阻塞，
     * 与改造前 {@code ThreadPoolExecutor.shutdown()} 的语义一致。
     */
    @Bean(name = "sshReadExecutor", destroyMethod = "shutdown")
    public ExecutorService sshReadExecutor() {
        // 每个 SSH 终端常驻一个阻塞式读循环线程，必须用虚拟线程：
        // 平台线程池的"先填队列再扩线程"策略会让第 5 个终端起的读任务滞留队列，
        // 导致 SSH 已连上但输出永不回写（前端表现为"已连接但没有返回"）。
        return Executors.newVirtualThreadPerTaskExecutor();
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
