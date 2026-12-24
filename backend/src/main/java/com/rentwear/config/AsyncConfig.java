package com.rentwear.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Luồng riêng cho thông báo và email (contract Iter4 10.4): không giữ khách phải chờ, email hỏng không chạm tới đơn. */
@Configuration
@EnableAsync
public class AsyncConfig {
    public static final String NOTIFY_EXECUTOR = "notifyExecutor";

    /** Một luồng: email gửi lần lượt, không bao giờ chiếm quá một kết nối DB. Đầy 500 việc thì việc mới bị từ chối. */
    @Bean(NOTIFY_EXECUTOR)
    ThreadPoolTaskExecutor notifyExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("notify-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
