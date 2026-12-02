package com.zhou.internhelper.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时把岗位 rawLocation 的全部 base 回填到 job_location 表。
 * 首段与 job 主地点一致，其余城市入库后即可被 EXISTS 筛选命中。
 */
@Component
public class JobLocationBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(JobLocationBackfillRunner.class);

    private final JobService jobService;

    public JobLocationBackfillRunner(JobService jobService) {
        this.jobService = jobService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int changed = jobService.backfillJobLocations();
            if (changed > 0) {
                log.info("已回填 {} 条岗位的多 base 地点（job_location）", changed);
            }
        } catch (Exception e) {
            // 回填失败不应阻断应用启动：旧的主表筛选仍可用
            log.warn("job_location 回填失败，沿用主表地点筛选：{}", e.getMessage());
        }
    }
}
