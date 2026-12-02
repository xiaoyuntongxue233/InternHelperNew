package com.zhou.internhelper.service;

import com.zhou.internhelper.config.AiProperties;
import com.zhou.internhelper.config.BillingProperties;
import com.zhou.internhelper.config.GreetingProperties;
import com.zhou.internhelper.entity.AppSetting;
import com.zhou.internhelper.repository.AppSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BYO Key 防误清契约测试（P1）。
 * 关键语义：apiKey 传空串/null = 不修改；clearApiKey=true 才清空。
 * 用 JDK 动态代理内存桩，验证真正写进 Repository 的值。
 */
class ApiKeySafetyTest {

    private static final String BYO_KEY = "ai.byo-api-key";
    private Map<String, AppSetting> store;
    private SecretCipher cipher;
    private SettingsService service;

    @BeforeEach
    void setUp() {
        store = new LinkedHashMap<>();
        cipher = new SecretCipher("test-key".getBytes());
        AppSettingRepository repo = (AppSettingRepository) Proxy.newProxyInstance(
                AppSettingRepository.class.getClassLoader(),
                new Class<?>[]{AppSettingRepository.class},
                (p, m, a) -> switch (m.getName()) {
                    case "findById" -> Optional.ofNullable(store.get((String) a[0]));
                    case "save" -> { AppSetting s = (AppSetting) a[0]; store.put(s.getSettingKey(), s); yield s; }
                    case "findAll" -> java.util.List.copyOf(store.values());
                    case "existsById" -> store.containsKey(a[0]);
                    case "toString" -> "AppSettingRepoStub";
                    default -> null;
                });
        service = new SettingsService(repo, new AiProperties(), new BillingProperties(),
                new GreetingProperties(), cipher);
    }

    private void seedKey(String plain) {
        store.put(BYO_KEY, new AppSetting(BYO_KEY, cipher.encrypt(plain)));
    }

    private String storedKey() {
        AppSetting row = store.get(BYO_KEY);
        return row == null ? null : cipher.decrypt(row.getSettingValue());
    }

    @Test
    void 空串apiKey不修改原Key() {
        seedKey("sk-original-key-1234");
        service.update(Map.of("apiKey", ""));
        assertEquals("sk-original-key-1234", storedKey(), "空串必须保持原值，不能清空");
    }

    @Test
    void null值apiKey不修改原Key() {
        seedKey("sk-original-key-1234");
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("apiKey", null);
        service.update(patch);
        assertEquals("sk-original-key-1234", storedKey());
    }

    @Test
    void 全名空串同样不修改() {
        seedKey("sk-original-key-1234");
        service.update(Map.of(BYO_KEY, "   "));
        assertEquals("sk-original-key-1234", storedKey(), "全名 + 空白串也应跳过");
    }

    @Test
    void 非空Key正常覆盖() {
        seedKey("sk-original-key-1234");
        service.update(Map.of("apiKey", "sk-new-key-5678"));
        assertEquals("sk-new-key-5678", storedKey());
    }

    @Test
    void 显式clearApiKey才清空() {
        seedKey("sk-original-key-1234");
        service.update(Map.of("clearApiKey", true));
        assertNull(storedKey(), "显式清空才生效");
        assertEquals("", store.get(BYO_KEY).getSettingValue(), "清空后库里存空值");
    }

    @Test
    void clearApiKeyFalse不清空() {
        seedKey("sk-original-key-1234");
        service.update(Map.of("clearApiKey", false));
        assertEquals("sk-original-key-1234", storedKey());
    }

    @Test
    void 空串与clearApiKey同现时显式清空优先() {
        seedKey("sk-original-key-1234");
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("apiKey", "");
        patch.put("clearApiKey", true);
        service.update(patch);
        assertNull(storedKey());
    }

    @Test
    void validatePatch放行clearApiKey但拒绝非法值() {
        assertDoesNotThrow(() -> service.validatePatch(Map.of("clearApiKey", true)));
        assertDoesNotThrow(() -> service.validatePatch(Map.of("clearApiKey", "false")));
        assertThrows(IllegalArgumentException.class,
                () -> service.validatePatch(Map.of("clearApiKey", "yes")));
    }

    @Test
    void validatePatch放行空apiKey() {
        assertDoesNotThrow(() -> service.validatePatch(Map.of("apiKey", "")));
        assertDoesNotThrow(() -> service.validatePatch(Map.of(BYO_KEY, "")));
    }
}
