package com.zhou.internhelper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class P0FeaturesTest {

    @Test
    void 备份格式校验拒绝非法文件() {
        BackupService service = new BackupService(null);
        assertThrows(IllegalArgumentException.class, () -> service.restore(Map.of("format", "other")));
        assertThrows(IllegalArgumentException.class, () -> service.restore(Map.of("format", BackupService.FORMAT)));
    }

    @Test
    void 备份导出包含八张核心表() {
        JdbcTemplate jdbc = new JdbcTemplate() {
            @Override
            public List<Map<String, Object>> queryForList(String sql) {
                return List.of();
            }
        };
        BackupService service = new BackupService(jdbc);
        Map<String, Object> result = service.export();
        assertEquals(BackupService.FORMAT, result.get("format"));
        @SuppressWarnings("unchecked")
        Map<String, Object> tables = (Map<String, Object>) result.get("tables");
        assertEquals(10, tables.size());
        assertTrue(tables.containsKey("job"));
        assertTrue(tables.containsKey("job_location"), "多 base 地点表必须纳入备份");
        assertTrue(tables.containsKey("greeting_template"));
        assertTrue(tables.containsKey("app_setting"));
    }

    @Test
    void 导入预览区分新增与冲突() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JobService jobs = new JobService(null, null, null, null, null) {
            @Override
            public Optional<Job> findDuplicate(Job job) {
                if ("已存在公司".equals(job.getCompany())) {
                    Job existing = new Job();
                    existing.setId(7L);
                    return Optional.of(existing);
                }
                return Optional.empty();
            }
        };
        ImportService service = new ImportService(jobs, null, mapper);
        var body = mapper.readTree("{\"jobs\":[{\"company\":\"新公司\",\"title\":\"岗位A\"},"
                + "{\"company\":\"已存在公司\",\"title\":\"岗位B\"},{\"title\":\"缺公司\"}]}");
        Map<String, Object> preview = service.preview(body);
        assertEquals(2, preview.get("received"));
        assertEquals(1, preview.get("add"));
        assertEquals(1, preview.get("conflict"));
        assertEquals(1, preview.get("invalid"));
    }

    @Test
    void 阶段白名单归一() {
        JobService service = new JobService(null, null, null, null, null);
        assertEquals("INTERVIEW", service.normalizeStage("interview"));
        assertEquals("NEW", service.normalizeStage("随便写的"));
        assertEquals("NEW", service.normalizeStage(null));
    }

    @Test
    void 同步任务拒绝全为高阶段岗位() {
        Map<Long, Job> store = Map.of(
                2L, stageJob(2L, "INTERVIEW"),
                3L, stageJob(3L, "CLOSED"));
        JobRepository repo = (JobRepository) Proxy.newProxyInstance(
                JobRepository.class.getClassLoader(), new Class<?>[]{JobRepository.class},
                (proxy, method, args) -> "findByIdAndDeletedFalse".equals(method.getName())
                        ? Optional.ofNullable(store.get(args[0])) : null);
        JobService jobs = new JobService(null, null, null, null, null);
        ChatStageSyncService service = new ChatStageSyncService(12231, "", "", repo, jobs);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.submit(List.of(2L, 3L)));
        assertTrue(error.getMessage().contains("面试中/已结束"));
    }

    private Job stageJob(Long id, String stage) {
        Job job = new Job();
        job.setId(id);
        job.setStage(stage);
        return job;
    }

    @Test
    void 会话阶段同步拒绝空选择() {
        ChatStageSyncService service = new ChatStageSyncService(12231, "", "", null, null);
        assertThrows(IllegalArgumentException.class, () -> service.submit(List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.submit(null));
    }

    @Test
    void 更新日期可解析() {
        assertEquals(LocalDate.of(2026, 11, 22), LocalDate.parse("2026-11-22"));
    }
}
