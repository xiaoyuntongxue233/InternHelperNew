package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.GreetingTemplate;
import com.zhou.internhelper.repository.GreetingTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class GreetingTemplateServiceTest {

    private final Map<String, GreetingTemplate> store = new LinkedHashMap<>();
    private final AtomicLong seq = new AtomicLong(0);
    private GreetingTemplateService service;

    @BeforeEach
    void setUp() {
        GreetingTemplateRepository repo = (GreetingTemplateRepository) Proxy.newProxyInstance(
                GreetingTemplateRepository.class.getClassLoader(),
                new Class<?>[]{GreetingTemplateRepository.class},
                (proxy, method, args) -> handle(method.getName(), args));
        service = new GreetingTemplateService(repo);
    }

    private Object handle(String name, Object[] args) {
        switch (name) {
            case "save": {
                GreetingTemplate entity = (GreetingTemplate) args[0];
                if (entity.getId() == null) entity.setId(seq.incrementAndGet());
                store.put(entity.getCode(), entity);
                return entity;
            }
            case "findByCode":
                return Optional.ofNullable(store.get(String.valueOf(args[0])));
            case "findByEnabledTrueOrderByIdAsc":
                return List.copyOf(store.values());
            case "delete":
                store.remove(((GreetingTemplate) args[0]).getCode());
                return null;
            default:
                return null;
        }
    }

    private static final String VALID =
            "您好，我是{{school}}，熟悉{{skillClause}}，可实习{{months}}个月，每周{{days}}天，期待回复。";

    @Test
    void 创建并渲染自定义模板() {
        var created = service.create("面试版", VALID);
        assertTrue(created.code().startsWith("custom_"));
        assertTrue(created.editable());

        Map<String, String> vars = Map.of(
                "school", "某大学", "skillClause", "熟悉 Java", "months", "3", "days", "5");
        var rendered = service.renderById(created.code(), vars);
        assertEquals(created.code(), rendered.templateId());
        assertTrue(rendered.text().contains("某大学"));
        assertTrue(rendered.text().contains("3个月"));
    }

    @Test
    void 未知占位符被拒绝() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.create("坏模板", "您好，我是{{school}}，{{notAllowed}}，期待回复。"));
        assertTrue(error.getMessage().contains("notAllowed"));
    }

    @Test
    void 写死月数天数被拒绝() {
        assertThrows(IllegalArgumentException.class,
                () -> service.create("坏模板", "您好，我是{{school}}，可实习 3 个月，每周 5 天，期待回复。"));
    }

    @Test
    void 缺少身份占位符被拒绝() {
        assertThrows(IllegalArgumentException.class,
                () -> service.create("坏模板", "本人熟悉{{skillClause}}，可实习{{months}}个月，期待回复。"));
    }

    @Test
    void 自定义模板优先于个人资料风格() {
        var created = service.create("面试版", VALID);
        assertEquals(created.code(), service.effectiveTemplateId(created.code(), "formal"));
        assertEquals("formal", service.effectiveTemplateId("concise", "formal"));
    }

    @Test
    void 删除自定义模板后列表不再包含() {
        var created = service.create("面试版", VALID);
        service.delete(created.code());
        assertTrue(service.list().stream().noneMatch(t -> t.code().equals(created.code())));
    }

    @Test
    void 变量元数据覆盖全部白名单且含中文名与解释() {
        var views = service.slotViews();
        assertEquals(service.allowedSlots().size(), views.size());
        for (var v : views) {
            assertTrue(service.allowedSlots().contains(v.name()), v.name() + " 不在白名单");
            assertNotNull(v.label(), v.name() + " 缺中文名");
            assertFalse(v.label().isBlank(), v.name() + " 中文名为空");
            assertNotNull(v.desc(), v.name() + " 缺解释");
            assertFalse(v.desc().isBlank(), v.name() + " 解释为空");
        }
        var months = views.stream().filter(v -> v.name().equals("months")).findFirst().orElseThrow();
        assertEquals("实习月数", months.label());
    }
}
