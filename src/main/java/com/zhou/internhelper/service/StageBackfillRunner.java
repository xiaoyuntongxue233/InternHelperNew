package com.zhou.internhelper.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 启动时补齐历史岗位的 stage 字段；已有值不动。 */
@Component
public class StageBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StageBackfillRunner.class);

    private final JobService jobService;

    public StageBackfillRunner(JobService jobService) {
        this.jobService = jobService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int changed = jobService.backfillStages();
        if (changed > 0) {
            log.info("已回填 {} 条历史岗位的跟进阶段", changed);
        }
    }
}
