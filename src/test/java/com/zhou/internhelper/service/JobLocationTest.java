package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.entity.JobLocation;
import com.zhou.internhelper.repository.ApplicationRecordRepository;
import com.zhou.internhelper.repository.JobLocationRepository;
import com.zhou.internhelper.repository.JobRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 多 base 地点落库契约测试：
 * 用 JDK 动态代理桩记录 deleteByJobId / saveAll 调用，验证同步逻辑（项目惯例不用 Mockito）。
 */
class JobLocationTest {

    /** 记录一次 saveAll 的入参，并让 findByJobId 返回它（模拟落库后的状态） */
    private static final class RepoStub {
        List<JobLocation> stored = new ArrayList<>();
        int deletes = 0;
        int saves = 0;

        JobLocationRepository repo() {
            return (JobLocationRepository) Proxy.newProxyInstance(
                    JobLocationRepository.class.getClassLoader(),
                    new Class<?>[]{JobLocationRepository.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "deleteByJobId" -> { deletes++; stored = new ArrayList<>(); yield null; }
                        case "saveAll" -> {
                            saves++;
                            @SuppressWarnings("unchecked")
                            var rows = (Iterable<JobLocation>) a[0];
                            for (JobLocation l : rows) stored.add(l);
                            yield stored;
                        }
                        case "findByJobIdOrderBySortOrderAsc" -> new ArrayList<>(stored);
                        case "toString" -> "JobLocationRepoStub";
                        default -> null;
                    });
        }
    }

    private JobService service(JobLocationRepository repo) {
        JobRepository jobRepo = (JobRepository) Proxy.newProxyInstance(
                JobRepository.class.getClassLoader(), new Class<?>[]{JobRepository.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "JobRepoStub" : null);
        ApplicationRecordRepository rec = (ApplicationRecordRepository) Proxy.newProxyInstance(
                ApplicationRecordRepository.class.getClassLoader(), new Class<?>[]{ApplicationRecordRepository.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "RecStub" : null);
        EntityManager em = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(), new Class<?>[]{EntityManager.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "EmStub" : null);
        return new JobService(jobRepo, new RegionCatalog(), new MetaParser(), em, rec, repo);
    }

    private Job job(long id, String raw) {
        Job j = new Job();
        j.setId(id);
        j.setRawLocation(raw);
        j.setCity("北京");
        return j;
    }

    @Test
    void 华为十三base全部落库且排序正确() {
        RepoStub stub = new RepoStub();
        JobService svc = service(stub.repo());
        String raw = "北京/上海/东莞/南京/武汉/西安/成都/深圳/杭州/苏州/长沙/济南/合肥";

        boolean changed = svc.syncJobLocations(job(546L, raw));

        assertTrue(changed);
        assertEquals(1, stub.deletes);
        assertEquals(1, stub.saves);
        assertEquals(13, stub.stored.size(), "13 个城市一个都不能丢");
        assertEquals("北京", stub.stored.get(0).getCity());
        assertEquals("合肥", stub.stored.get(12).getCity());
        for (int i = 0; i < stub.stored.size(); i++) {
            assertEquals(i, stub.stored.get(i).getSortOrder(), "sortOrder 必须连续");
            assertEquals(546L, stub.stored.get(i).getJobId());
        }
    }

    @Test
    void 内容未变时跳过写库保持幂等() {
        RepoStub stub = new RepoStub();
        JobService svc = service(stub.repo());
        Job j = job(540L, "上海市、杭州市");

        assertTrue(svc.syncJobLocations(j), "首次应写入");
        int savesAfterFirst = stub.saves;
        boolean second = svc.syncJobLocations(j);

        assertFalse(second, "内容未变不应重复写");
        assertEquals(savesAfterFirst, stub.saves);
        assertEquals(2, stub.stored.size());
    }

    @Test
    void rawLocation为空时回退到主表city() {
        RepoStub stub = new RepoStub();
        JobService svc = service(stub.repo());

        svc.syncJobLocations(job(11L, null));

        assertEquals(1, stub.stored.size());
        assertEquals("北京", stub.stored.get(0).getCity());
    }

    @Test
    void 无Repository时同步为安全空操作() {
        JobService svc = service(null);
        assertFalse(svc.syncJobLocations(job(1L, "北京/上海")));
        assertEquals(0, svc.backfillJobLocations());
    }

    @Test
    void 单base岗位也落一行供筛选统一() {
        RepoStub stub = new RepoStub();
        JobService svc = service(stub.repo());
        svc.syncJobLocations(job(3L, "北京海淀区"));
        assertEquals(1, stub.stored.size());
        assertEquals("海淀区", stub.stored.get(0).getDistrict());
    }
}
