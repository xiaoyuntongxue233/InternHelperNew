package com.zhou.internhelper.service;

import com.zhou.internhelper.config.BillingProperties;
import com.zhou.internhelper.config.CandidateProperties;
import com.zhou.internhelper.config.GreetingProperties;
import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.CandidateProfileRepository;
import com.zhou.internhelper.repository.GreetingRuleRepository;
import com.zhou.internhelper.service.SettingsService.SettingsSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * U-01：GreetingService 层缓存行为。
 * 用匿名子类 stub（AiGreetingClient/AiQuotaService/SettingsService 均为 class，
 * 项目既有约定不用 Mockito 代理这些类）。验证二次生成只调用一次模型、force 绕过、失效后重算。
 */
class GreetingServiceCacheTest {

    private final AtomicInteger polishCalls = new AtomicInteger();
    private GreetingCache cache;
    private GreetingService service;
    private Job job;

    @BeforeEach
    void setUp() {
        GreetingRuleRepository rules = ruleRepoStub();
        CandidateProfileRepository profiles = profileRepoStub();

        GreetingTemplateService templates = new GreetingTemplateService(null);
        SettingsService settings = settingsStub("AI");
        AiQuotaService quota = quotaStub();
        AiGreetingClient ai = aiStub();
        cache = new GreetingCache(30, true);

        service = new GreetingService(rules, profiles, new CandidateProperties(), templates,
                ai, quota, new GreetingProperties(), settings, cache);

        job = new Job();
        job.setId(1L);
        job.setCompany("测试公司");
        job.setTitle("Java 实习生");
        job.setSkills("Java,Spring");
        job.setJdText("实习 3 个月，每周 5 天");
    }

    private SettingsService settingsStub(String engine) {
        SettingsSnapshot snap = new SettingsSnapshot(engine, "concise", false, "", "", "BYO",
                "", "", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                5000, 1000, BigDecimal.TEN);
        return new SettingsService(null, null, new BillingProperties(), new GreetingProperties(), null, null) {
            @Override
            public SettingsSnapshot snapshot() {
                return snap;
            }
        };
    }

    private AiQuotaService quotaStub() {
        return new AiQuotaService(null, null) {
            @Override
            public BigDecimal estimateCost(String prompt) {
                return BigDecimal.ZERO;
            }

            @Override
            public synchronized BigDecimal reserve(BigDecimal estimatedCost) {
                return BigDecimal.ZERO;
            }

            @Override
            public synchronized void release(BigDecimal reserved) {
                // no-op
            }

            @Override
            public void charge(Long jobId, String templateId, int promptTokens, int cacheHitTokens,
                               int completionTokens, boolean usageReported, BigDecimal estimatedCost,
                               String promptVersion) {
                // no-op，避免写库
            }
        };
    }

    private AiGreetingClient aiStub() {
        return new AiGreetingClient(null, null, null) {
            @Override
            public AiResult polish(String prompt) {
                polishCalls.incrementAndGet();
                return new AiResult("您好，我是某大学的本科生，对贵公司的这个岗位非常感兴趣。具备岗位相关的基础能力，参与过多个开发项目，具备良好的沟通能力和团队协作精神。实习时间可以稳定3个月，每周5天到岗，希望有机会加入团队贡献自己的力量，谢谢。",
                        10, 20, 0, true);
            }
        };
    }

    @Test
    void AI模式相同输入二次生成只调用模型一次() {
        GreetingService.Greeting first = service.generate(job);
        GreetingService.Greeting second = service.generate(job);

        assertEquals("AI", first.engine());
        assertEquals(1, polishCalls.get(), "二次生成应命中缓存，只调用一次模型");
        assertEquals(first.message(), second.message());
        assertEquals(1, cache.size());
    }

    @Test
    void force重新生成必定绕过缓存() {
        service.generate(job);
        service.generate(job, null, null, true);
        assertEquals(2, polishCalls.get());
    }

    @Test
    void 岗位失效后重新调用模型() {
        service.generate(job);
        service.invalidateJob(job.getId());
        service.generate(job);
        assertEquals(2, polishCalls.get());
    }

    @Test
    void RULE模式不缓存也不调用模型() {
        SettingsService ruleSettings = settingsStub("RULE");
        GreetingService ruleService = new GreetingService(
                ruleRepoStub(), profileRepoStub(),
                new CandidateProperties(), new GreetingTemplateService(null), aiStub(), quotaStub(),
                new GreetingProperties(), ruleSettings, cache);

        GreetingService.Greeting a = ruleService.generate(job);
        GreetingService.Greeting b = ruleService.generate(job);

        assertEquals("RULE", a.engine());
        assertEquals(0, cache.size(), "RULE 结果不应进入缓存");
        assertEquals(a.message(), b.message());
    }

    // ===== 轻量仓储桩（JDK 动态代理，接口类型，历史验证可行）=====
    private static GreetingRuleRepository ruleRepoStub() {
        return (GreetingRuleRepository) java.lang.reflect.Proxy.newProxyInstance(
                GreetingRuleRepository.class.getClassLoader(),
                new Class<?>[]{GreetingRuleRepository.class},
                (p, m, a) -> switch (m.getName()) {
                    case "findByEnabledTrueOrderByPriorityAsc", "findAll" -> List.of();
                    case "findById" -> Optional.empty();
                    case "toString" -> "RuleRepoStub";
                    default -> null;
                });
    }

    private static CandidateProfileRepository profileRepoStub() {
        return (CandidateProfileRepository) java.lang.reflect.Proxy.newProxyInstance(
                CandidateProfileRepository.class.getClassLoader(),
                new Class<?>[]{CandidateProfileRepository.class},
                (p, m, a) -> switch (m.getName()) {
                    case "findById" -> Optional.empty();
                    case "toString" -> "ProfileRepoStub";
                    default -> null;
                });
    }
}
