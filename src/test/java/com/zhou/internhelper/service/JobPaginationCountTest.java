package com.zhou.internhelper.service;

import com.zhou.internhelper.repository.ApplicationRecordRepository;
import com.zhou.internhelper.repository.JobRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * U-02：游标分页不执行 COUNT(*)，offset 模式保留精确总数。
 * 通过 JPQL 文本识别 count 查询并计数，避免依赖真实数据库。
 */
class JobPaginationCountTest {

    private record Stub(JobService service, AtomicInteger countCalls) {
    }

    private Stub stubWith(int singleResult) {
        AtomicInteger countCalls = new AtomicInteger();
        Query queryStub = (Query) Proxy.newProxyInstance(
                Query.class.getClassLoader(),
                new Class<?>[]{Query.class, TypedQuery.class},
                (p, m, a) -> switch (m.getName()) {
                    case "setParameter" -> null;
                    case "getSingleResult" -> Long.valueOf(singleResult);
                    case "getResultList" -> List.of();
                    case "toString" -> "QueryStub";
                    default -> null;
                });

        EntityManager em = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (p, m, a) -> {
                    if ("createQuery".equals(m.getName()) && a.length > 0 && a[0] instanceof String jpql) {
                        if (jpql.contains("count(")) {
                            countCalls.incrementAndGet();
                        }
                    }
                    return queryStub;
                });

        JobRepository repo = (JobRepository) Proxy.newProxyInstance(
                JobRepository.class.getClassLoader(),
                new Class<?>[]{JobRepository.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "RepoStub" : null);
        ApplicationRecordRepository rec = (ApplicationRecordRepository) Proxy.newProxyInstance(
                ApplicationRecordRepository.class.getClassLoader(),
                new Class<?>[]{ApplicationRecordRepository.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "RecordRepoStub" : null);

        return new Stub(new JobService(repo, new RegionCatalog(), new MetaParser(), em, rec), countCalls);
    }

    @Test
    void 游标模式不执行COUNT且total为负一() {
        Stub stub = stubWith(42);
        var result = stub.service().search(null, null, null, null, null, null,
                null, null, null, null, 20);

        assertEquals(0, stub.countCalls().get(), "游标模式必须跳过 COUNT(*)");
        assertEquals(-1L, result.get("total"));
        assertEquals("cursor", result.get("mode"));
        assertEquals(false, result.get("hasMore"));
    }

    @Test
    void offset模式仍执行COUNT并返回精确总数() {
        Stub stub = stubWith(42);
        var result = stub.service().search(null, null, null, null, null, null,
                null, 1, null, null, 20);

        assertEquals(1, stub.countCalls().get(), "offset 模式必须执行 COUNT(*) 用于总页数");
        assertEquals(42L, result.get("total"));
        assertEquals("offset", result.get("mode"));
    }

    @Test
    void 排序触发的offset模式也执行COUNT() {
        Stub stub = stubWith(7);
        var result = stub.service().search(null, null, null, null, null, null,
                null, null, "id", "asc", 20);

        assertEquals(1, stub.countCalls().get());
        assertEquals(7L, result.get("total"));
    }

    @Test
    void 两种模式size上限均为100() {
        Stub stub = stubWith(0);
        var cursor = stub.service().search(null, null, null, null, null, null,
                null, null, null, null, 1000);
        var offset = stub.service().search(null, null, null, null, null, null,
                null, 1, null, null, 1000);
        assertEquals(100, cursor.get("size"));
        assertEquals(100, offset.get("size"));
    }
}
