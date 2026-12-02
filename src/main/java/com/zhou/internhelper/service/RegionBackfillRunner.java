package com.zhou.internhelper.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 启动时清除多 base 地址解析产生的伪区县；rawLocation 原串保留。 */
@Component
public class RegionBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RegionBackfillRunner.class);

    private final JobService jobService;

    public RegionBackfillRunner(JobService jobService) {
        this.jobService = jobService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int changed = jobService.backfillRegions();
        if (changed > 0) {
            log.info("已回填 {} 条岗位的多 base 地址区县字段", changed);
        }
    }
}
