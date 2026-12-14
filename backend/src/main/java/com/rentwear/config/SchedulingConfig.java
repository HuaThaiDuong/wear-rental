package com.rentwear.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Bật @Scheduled (OrderExpiryService chạy mỗi 60 giây). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
