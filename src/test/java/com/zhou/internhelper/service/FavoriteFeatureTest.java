package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.ApplicationRecordRepository;
import com.zhou.internhelper.repository.JobRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class FavoriteFeatureTest {

    private final Map<Long, Job> store = new LinkedHashMap<>();
    private final AtomicLong seq = new AtomicLong(0);
    private JobService service;

    @BeforeEach
    void setUp() {
        JobRepository repo = (JobRepository) Proxy.newProxyInstance(
                JobRepository.class.getClassLoader(), new Class<?>[]{JobRepository.class},
                (proxy, method, args) -> handle(method.getName(), args));
        service = new JobService(repo, new RegionCatalog(), new MetaParser(),
                (EntityManager) Proxy.newProxyInstance(EntityManager.class.getClassLoader(),
                        new Class<?>[]{EntityManager.class}, (p, m, a) -> null),
                (ApplicationRecordRepository) Proxy.newProxyInstance(
                        ApplicationRecordRepository.class.getClassLoader(),
                        new Class<?>[]{ApplicationRecordRepository.class}, (p, m, a) -> null));
    }

    private Object handle(String name, Object[] args) {
        switch (name) {
            case "save":
            case "saveAndFlush": {
                Job job = (Job) args[0];
                if (job.getId() == null) job.setId(seq.incrementAndGet());
                store.put(job.getId(), job);
                return job;
            }
            case "findByIdAndDeletedFalse": {
                Job job = store.get(args[0]);
                return job != null && !job.isDeleted() ? Optional.of(job) : Optional.empty();
            }
            case "findAll":
                return new ArrayList<>(store.values());
            case "countByFavoriteTrueAndDeletedFalse":
                return store.values().stream().filter(j -> j.isFavorite() && !j.isDeleted()).count();
            default:
                return null;
        }
    }

    @Test
    void 收藏与取消收藏维护时间戳() {
        Job job = new Job();
        job.setCompany("测试公司");
        job.setTitle("岗位A");
        store.put(1L, job);
        job.setId(1L);

        Job favorite = service.setFavorite(1L, true);
        assertTrue(favorite.isFavorite());
        assertNotNull(favorite.getFavoriteAt());

        Job unfavorite = service.setFavorite(1L, false);
        assertFalse(unfavorite.isFavorite());
        assertNull(unfavorite.getFavoriteAt());
    }

    @Test
    void 软删岗位不能收藏() {
        Job job = new Job();
        job.setId(2L);
        job.setDeleted(true);
        store.put(2L, job);
        assertThrows(IllegalArgumentException.class, () -> service.setFavorite(2L, true));
    }

    @Test
    void 批量收藏跳过软删并统计正确() {
        Job a = new Job(); a.setId(3L); store.put(3L, a);
        Job b = new Job(); b.setId(4L); b.setDeleted(true); store.put(4L, b);
        Job c = new Job(); c.setId(5L); store.put(5L, c);

        int changed = service.batchSetFavorite(List.of(3L, 4L, 5L), true);
        assertEquals(2, changed);
        assertTrue(a.isFavorite());
        assertTrue(c.isFavorite());
        assertEquals(2, service.countFavorites());

        int cleared = service.batchSetFavorite(List.of(3L, 5L), false);
        assertEquals(2, cleared);
        assertEquals(0, service.countFavorites());
    }

    @Test
    void 列表改状态会同步看板阶段() {
        Job job = new Job();
        job.setId(7L);
        job.setStatus("NEW");
        store.put(7L, job);

        assertEquals("CONTACTED", service.updateStatus(7L, "CONTACTED").getStage());
        assertEquals("CLOSED", service.updateStatus(7L, "SKIPPED").getStage());
        assertEquals("NEW", service.updateStatus(7L, "NEW").getStage());
    }

    @Test
    void 仅更新阶段时保留下次跟进日期() {
        Job job = new Job();
        job.setId(8L);
        job.setNextFollowAt(LocalDate.of(2026, 11, 30));
        store.put(8L, job);

        Job result = service.updateStage(8L, "INTERVIEW");
        assertEquals("INTERVIEW", result.getStage());
        assertEquals("CONTACTED", result.getStatus());
        assertEquals(LocalDate.of(2026, 11, 30), result.getNextFollowAt());
    }

    @Test
    void 启动回填只补齐空阶段并保留已有阶段() {
        Job a = new Job(); a.setId(10L); a.setStatus("CONTACTED"); a.setStage(null); store.put(10L, a);
        Job b = new Job(); b.setId(11L); b.setStatus("SKIPPED"); b.setStage(null); store.put(11L, b);
        Job c = new Job(); c.setId(12L); c.setStatus("NEW"); c.setStage(null); store.put(12L, c);
        Job d = new Job(); d.setId(13L); d.setStatus("NEW"); d.setStage("INTERVIEW"); store.put(13L, d);
        Job e = new Job(); e.setId(14L); e.setStatus("CONTACTED"); e.setStage("CLOSED"); store.put(14L, e);

        assertEquals(3, service.backfillStages());
        assertEquals("CONTACTED", a.getStage());
        assertEquals("CLOSED", b.getStage());
        assertEquals("NEW", c.getStage());
        assertEquals("INTERVIEW", d.getStage());
        assertEquals("CLOSED", e.getStage());
    }

    @Test
    void 收藏时间戳明确非当前时间也可保存() {
        Job job = new Job();
        job.setId(6L);
        store.put(6L, job);
        Job result = service.setFavorite(6L, true);
        assertNotNull(result.getFavoriteAt());
        assertTrue(result.getFavoriteAt().isBefore(LocalDateTime.now().plusMinutes(1)));
    }
}
