package com.upimesh.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Concurrent execution configuration.
 *
 * The mesh routing layer needs parallel propagation, the retry engine needs
 * its own scheduler, and bridge ingestion must not block on settlement.
 *
 * Separating pools prevents one slow workload from starving another —
 * a common cause of cascading failure in distributed systems.
 */
@Configuration
public class AsyncConfig {

    /** Pool used for bridge ingestion (high-priority, payment critical path). */
    @Bean(name = "ingestionExecutor")
    public TaskExecutor ingestionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(8);
        executor.setMaxPoolSize(32);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("ingest-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /** Pool for the retry/recovery engine. */
    @Bean(name = "retryExecutor")
    public TaskExecutor retryExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("retry-");
        executor.initialize();
        return executor;
    }

    /** Pool for mesh gossip simulation. */
    @Bean(name = "meshExecutor")
    public TaskExecutor meshExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("mesh-");
        executor.initialize();
        return executor;
    }

    /** Pool for fraud-detection rule evaluation (CPU-bound). */
    @Bean(name = "fraudExecutor")
    public Executor fraudExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("fraud-");
        executor.initialize();
        return executor;
    }
}
