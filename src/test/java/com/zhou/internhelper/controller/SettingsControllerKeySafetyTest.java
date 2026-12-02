package com.zhou.internhelper.controller;

import com.zhou.internhelper.repository.AiUsageRepository;
import com.zhou.internhelper.service.AiGreetingClient;
import com.zhou.internhelper.service.AiQuotaService;
import com.zhou.internhelper.service.SettingsService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * C-1b 契约测试：服务端真实 Key 不得发往临时公网地址；
 * 用户临时传入自己的 Key 时仍可用临时地址（保留测试便利性）。
 */
class SettingsControllerKeySafetyTest {

    // 用公网 IP 字面量，DNS 校验不依赖外网解析，测试稳定
    private static final String SAVED_URL = "https://8.8.8.8/v1";
    private static final String STORED_KEY = "sk-stored-real-key";

    private static SettingsService settingsStub() {
        SettingsService.SettingsSnapshot snap = new SettingsService.SettingsSnapshot(
                "RULE", "concise", true, SAVED_URL, "model-x", "BYO",
                STORED_KEY, "", BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, 8000, 300, BigDecimal.ZERO);
        // SettingsService 是 class，用匿名子类覆盖 snapshot()（不用动态代理）
        return new SettingsService(null, new com.zhou.internhelper.config.AiProperties(),
                new com.zhou.internhelper.config.BillingProperties(),
                new com.zhou.internhelper.config.GreetingProperties(), null) {
            @Override
            public SettingsSnapshot snapshot() {
                return snap;
            }
        };
    }

    private static AiQuotaService quotaStub() {
        // AiQuotaService 是 class，用匿名子类覆盖（不用动态代理）
        return new AiQuotaService(null, null) {
            @Override public synchronized boolean tryAcquireTestSlot() { return true; }
            @Override public BigDecimal estimateCost(String prompt, int maxTokens) { return BigDecimal.ZERO; }
            @Override public boolean canSpend(BigDecimal estimatedCost) { return true; }
        };
    }

    private static final class Capture {
        final AtomicInteger calls = new AtomicInteger();
        final AtomicReference<String> apiKey = new AtomicReference<>();
        final AtomicReference<String> baseUrl = new AtomicReference<>();

        AiGreetingClient client() {
            // AiGreetingClient 是 class，用匿名子类覆盖（不用动态代理）
            return new AiGreetingClient(null, null, null) {
                @Override
                public TestResult testConnection(String b, String m, String k, Integer t) {
                    calls.incrementAndGet();
                    baseUrl.set(b);
                    apiKey.set(k);
                    return AiGreetingClient.TestResult.failure("stub-response");
                }
            };
        }
    }

    private SettingsController controller(Capture cap) {
        AiUsageRepository usage = (AiUsageRepository) Proxy.newProxyInstance(
                AiUsageRepository.class.getClassLoader(), new Class<?>[]{AiUsageRepository.class},
                (p, m, a) -> "toString".equals(m.getName()) ? "UsageStub" : null);
        return new SettingsController(settingsStub(), quotaStub(), cap.client(), usage);
    }

    private static Map<String, String> body(String key, String url) {
        Map<String, String> b = new LinkedHashMap<>();
        if (key != null) b.put("apiKey", key);
        if (url != null) b.put("baseUrl", url);
        return b;
    }

    @Test
    void 真实Key配临时公网地址被拒绝() {
        Capture cap = new Capture();
        var result = controller(cap).test(body(null, "https://1.1.1.1/v1"));
        assertFalse(result.success());
        assertTrue(result.message().contains("已保存的接口地址"), result.message());
        assertEquals(0, cap.calls.get(), "不得用真实 Key 发起请求");
    }

    @Test
    void 真实Key配已保存地址放行() {
        Capture cap = new Capture();
        controller(cap).test(body(null, SAVED_URL));
        assertEquals(1, cap.calls.get());
        assertEquals(SAVED_URL, cap.baseUrl.get());
        assertEquals(STORED_KEY, cap.apiKey.get());
    }

    @Test
    void 已保存地址带尾斜杠仍视为等价() {
        Capture cap = new Capture();
        controller(cap).test(body(null, SAVED_URL + "/"));
        assertEquals(1, cap.calls.get(), "结尾斜杠应视为同一地址");
    }

    @Test
    void 临时Key配临时公网地址放行且用临时Key() {
        Capture cap = new Capture();
        controller(cap).test(body("sk-temp-user-key", "https://1.1.1.1/v1"));
        assertEquals(1, cap.calls.get());
        assertEquals("https://1.1.1.1/v1", cap.baseUrl.get());
        assertEquals("sk-temp-user-key", cap.apiKey.get(), "必须发出用户自己的 Key");
    }

    @Test
    void baseUrl等价判断忽略空白与尾斜杠() {
        assertTrue(SettingsController.sameBaseUrl(" https://a.example.com/v1 ", "https://a.example.com/v1/"));
        assertFalse(SettingsController.sameBaseUrl("https://a.example.com/v1", "https://b.example.com/v1"));
    }
}
