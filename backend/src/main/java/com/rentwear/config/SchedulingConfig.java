package com.rentwear.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Bật @Scheduled (OrderExpiryService mỗi 60 giây, JobRunner mỗi 5 phút). Mặc định một luồng: không job nào chạy chồng nhau. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
