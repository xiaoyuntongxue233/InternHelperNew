package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.CandidateProfile;
import com.zhou.internhelper.entity.Job;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * U-01：GreetingCache 键构造、TTL 与失效契约（不依赖 Spring 上下文）。
 */
class GreetingCacheTest {

    private final GreetingCache cache = new GreetingCache(30, true);

    @Test
    void 相同维度生成相同键() {
        String a = cache.key(1L, "AI", "concise", "ph1", "v1", "BYO", "concise");
        String b = cache.key(1L, "AI", "concise", "ph1", "v1", "BYO", "concise");
        assertEquals(a, b);
    }

    @Test
    void 任一维度变化生成不同键() {
        String base = cache.key(1L, "AI", "concise", "ph1", "v1", "BYO", "concise");
        assertNotEquals(base, cache.key(1L, "AI", "concise", "ph1", "v1", "PLATFORM", "concise"));
        assertNotEquals(base, cache.key(1L, "AI", "concise", "ph2", "v1", "BYO", "concise"));
        assertNotEquals(base, cache.key(1L, "AI", "formal", "ph1", "v1", "BYO", "concise"));
        assertNotEquals(base, cache.key(1L, "AI", "concise", "ph1", "v2", "BYO", "concise"));
        assertNotEquals(base, cache.key(2L, "AI", "concise", "ph1", "v1", "BYO", "concise"));
    }

    @Test
    void 资料不同字段变化反映到profileHash() {
        CandidateProfile p = new CandidateProfile();
        p.setName("张三");
        p.setSkills("Java");
        String h1 = cache.profileHash(p);
        p.setSkills("Java,Spring");
        assertNotEquals(h1, cache.profileHash(p), "技能变化必须改变哈希，触发缓存失效");
    }

    @Test
    void null资料有稳定哈希() {
        assertEquals("none", cache.profileHash(null));
    }

    @Test
    void 存取命中与未命中() {
        GreetingService.Greeting g = new GreetingService.Greeting("msg", "方向", 3, 5);
        String key = cache.key(1L, "AI", "concise", "ph", "v1", "BYO", "concise");
        assertTrue(cache.get(key).isEmpty());
        cache.put(key, g);
        assertEquals("msg", cache.get(key).orElseThrow().message());
    }

    @Test
    void 失效后不再命中() {
        GreetingService.Greeting g = new GreetingService.Greeting("msg", "方向", 3, 5);
        String key = cache.key(1L, "AI", "concise", "ph", "v1", "BYO", "concise");
        cache.put(key, g);
        cache.invalidateJob(1L);
        assertTrue(cache.get(key).isEmpty());
    }

    @Test
    void clear清空全部() {
        cache.put("k", new GreetingService.Greeting("m", "d", 3, 5));
        assertEquals(1, cache.size());
        cache.clear();
        assertEquals(0, cache.size());
    }

    @Test
    void 哈希为64位十六进制() {
        String h = cache.key(1L, "AI", "c", "p", "v1", "BYO", "c");
        assertTrue(h.matches("[0-9a-f]{64}"));
    }
}
