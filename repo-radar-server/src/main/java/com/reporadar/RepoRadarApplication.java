package com.reporadar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * RepoRadar 启动类。
 * <p>
 * 第一期用 Spring Scheduling + @Async 跑每日流水线，后续需要分布式调度时再换 XXL-JOB。
 */
@EnableAsync
@EnableScheduling
@ConfigurationPropertiesScan
@SpringBootApplication
public class RepoRadarApplication {

    public static void main(String[] args) {
        SpringApplication.run(RepoRadarApplication.class, args);
    }
}
