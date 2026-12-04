package com.zhou.internhelper.controller;

import com.zhou.internhelper.config.AiProperties;
import com.zhou.internhelper.dto.SettingsPatchRequest;
import com.zhou.internhelper.dto.TestConnectionRequest;
import com.zhou.internhelper.entity.AiUsage;
import com.zhou.internhelper.repository.AiUsageRepository;
import com.zhou.internhelper.service.AiGreetingClient;
import com.zhou.internhelper.service.AiQuotaService;
import com.zhou.internhelper.service.SafeUrlValidator;
import com.zhou.internhelper.service.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统设置接口。配置存数据库、热更新；API Key 只返回脱敏值。
 * 本应用无鉴权，仅限本机使用，不要部署到公网。
 */
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settings;
    private final AiQuotaService quota;
    private final AiGreetingClient aiClient;
    private final AiUsageRepository usageRepository;
    private final AiProperties aiProperties;

    /** 可信内网主机白名单，统一从 AiProperties 读取，避免多处配置不同步 */
    private java.util.List<String> allowedHosts() {
        return aiProperties == null ? java.util.List.of() : aiProperties.getAllowedHosts();
    }

    /** 兼容旧调用（4 参） */
    public SettingsController(SettingsService settings, AiQuotaService quota,
                              AiGreetingClient aiClient, AiUsageRepository usageRepository) {
        this(settings, quota, aiClient, usageRepository, null);
    }

    // 两个构造器并存时 Spring 无法自行选择，必须在目标构造器上显式标注；
    // 保留 4 参构造器只为兼容旧单测，运行时一律走下面这个 5 参版本。
    @org.springframework.beans.factory.annotation.Autowired
    public SettingsController(SettingsService settings, AiQuotaService quota,
                              AiGreetingClient aiClient, AiUsageRepository usageRepository,
                              AiProperties aiProperties) {
        this.settings = settings;
        this.quota = quota;
        this.aiClient = aiClient;
        this.usageRepository = usageRepository;
        this.aiProperties = aiProperties;
    }

    @GetMapping
    public Map<String, Object> get() {
        SettingsService.SettingsSnapshot s = settings.snapshot();
        Map<String, Object> map = new LinkedHashMap<>();
        String activeKey = s.useByo() ? s.byoApiKey() : s.platformApiKey();
        map.put("settings", s.toPublicMap(settings.maskKey(activeKey)));
        map.put("quota", quotaInfo());
        return map;
    }

    /** P2-2 批 1：边界格式由 DTO + Bean Validation 拦截，业务规则仍走 Service */
    @PutMapping
    public Map<String, Object> save(@Valid @RequestBody SettingsPatchRequest patch) {
        return save(patch.toPatch());
    }

    /** 兼容旧调用（含单测）；不参与 MVC 映射 */
    public Map<String, Object> save(Map<String, Object> patch) {
        settings.validatePatch(patch);
        SettingsService.SettingsSnapshot s = settings.update(patch);
        String activeKey = s.useByo() ? s.byoApiKey() : s.platformApiKey();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("success", true);
        map.put("settings", s.toPublicMap(settings.maskKey(activeKey)));
        map.put("quota", quotaInfo());
        return map;
    }

    /** P2-2 批 1：临时 Key 只在本次请求内存活，参数形态由 DTO 约束 */
    @PostMapping("/test-connection")
    public AiGreetingClient.TestResult test(@Valid @RequestBody(required = false) TestConnectionRequest dto) {
        return test(dto == null ? Map.of() : toBody(dto));
    }

    private static Map<String, String> toBody(TestConnectionRequest dto) {
        Map<String, String> body = new LinkedHashMap<>();
        put(body, "apiKey", dto.apiKey());
        put(body, "baseUrl", dto.baseUrl());
        put(body, "model", dto.model());
        put(body, "timeoutMs", dto.timeoutMs());
        return body;
    }

    private static void put(Map<String, String> body, String key, String value) {
        if (value != null) {
            body.put(key, value);
        }
    }

    /** 兼容旧调用（含单测）；不参与 MVC 映射 */
    public AiGreetingClient.TestResult test(Map<String, String> body) {
        // 1) 限流：所有尝试（含失败）都占名额，防止无鉴权场景下反复点击刷接口
        if (!quota.tryAcquireTestSlot()) {
            return AiGreetingClient.TestResult.failure("测试过于频繁，请 60 秒后再试。");
        }

        SettingsService.SettingsSnapshot s = settings.snapshot();
        Map<String, String> b = body == null ? Map.of() : body;
        String baseUrl = value(b, "baseUrl", s.baseUrl());
        // C-1：baseUrl 无论来自请求体还是快照，都必须通过主机白名单校验，
        // 否则「临时内网地址 + 服务端真实 Key」会把 Key 外带/探测内网
        if (baseUrl != null && !baseUrl.isBlank()) {
            try {
                SafeUrlValidator.validateAiBaseUrl(baseUrl, allowedHosts());
            } catch (IllegalArgumentException e) {
                return AiGreetingClient.TestResult.failure(e.getMessage());
            }
        }
        // 2) 按「本次实际使用的 Key」决定模式，而非当前快照开关：
        //    用户临时填了新 Key（且不等于平台 Key）→ BYO，不占用平台额度；
        //    留空或填的就是平台 Key → PLATFORM，走额度预检。
        String provided = b.get("apiKey");
        String platformKey = s.platformApiKey();
        // C-1b：只有「用户临时传入的 Key」才允许临时 baseUrl——此时发出去的是用户自己的 Key，
        // 不外带服务端凭据；只要用服务端真实 Key（BYO 已保存 Key 或平台 Key），
        // baseUrl 就必须锁定到已保存的可信地址，否则会把真实 Key 发给任意公网地址。
        boolean customKey = provided != null && !provided.isBlank()
                && !provided.trim().equals(platformKey);
        if (!customKey && !sameBaseUrl(baseUrl, s.baseUrl())) {
            return AiGreetingClient.TestResult.failure(
                    "使用已保存的 API Key 时，测试连接只能使用已保存的接口地址；"
                            + "如需测试新地址，请同时填入新的 API Key。");
        }
        String apiKey;
        boolean byo;
        if (customKey) {
            apiKey = provided.trim();
            byo = true;
        } else {
            apiKey = s.activeApiKey();
            byo = s.useByo();
        }
        String mode = byo ? "BYO" : "PLATFORM";

        String model = value(b, "model", s.model());
        Integer timeout = null;
        try {
            String t = value(b, "timeoutMs", null);
            if (t != null && !t.isBlank()) {
                timeout = Integer.parseInt(t);
            }
        } catch (NumberFormatException ignored) {
            timeout = null;
        }

        // 3) 预检：仅 PLATFORM 模式受额度约束。测试请求固定 max_tokens=1，避免虚高误拒
        BigDecimal estimate = quota.estimateCost(AiGreetingClient.TEST_PROMPT, 1);
        if (!byo && !quota.canSpend(estimate)) {
            return AiGreetingClient.TestResult.failure(
                    "默认额度已用完，测试连接已跳过；如需继续，请自行接入 API。");
        }

        // 4) 调用；5) 仅成功时记账，且按本次实际模式记录（鉴权失败/网络错误不扣费）
        AiGreetingClient.TestResult result = aiClient.testConnection(baseUrl, model, apiKey, timeout);
        if (result.success()) {
            quota.charge(null, "test-connection", result.promptTokens(), result.cacheHitTokens(),
                    result.completionTokens(), result.usageReported(), estimate, "test", mode);
        }
        return result;
    }

    @GetMapping("/usage")
    public List<Map<String, Object>> usage() {
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (AiUsage row : usageRepository.findTop20ByOrderByCreatedAtDesc()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("createdAt", row.getCreatedAt());
            item.put("mode", row.getMode());
            // BYO 记录的 costCny 恒为 0，统一按当前单价从 token 估算，避免列表与汇总不一致
            item.put("costCny", quota.estimatedCostCny(row).toPlainString());
            result.add(item);
        }
        return result;
    }

    private Map<String, Object> quotaInfo() {
        BigDecimal used = quota.usedCny();
        BigDecimal budget = settings.snapshot().budgetCny();
        BigDecimal remaining = quota.remainingCny();
        Map<String, Object> byo = quota.byoUsage();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("usedCny", used.toPlainString());
        map.put("budgetCny", budget.toPlainString());
        map.put("remainingCny", remaining.toPlainString());
        map.put("mode", settings.snapshot().useByo() ? "BYO" : "PLATFORM");
        map.put("percentUsed", budget.signum() == 0 ? 0
                : used.multiply(BigDecimal.valueOf(100)).divide(budget, 0, RoundingMode.HALF_UP).intValue());
        map.put("byoUsedCny", byo.get("usedCny"));
        map.put("byoCalls", byo.get("calls"));
        return map;
    }

    private String value(Map<String, String> body, String key, String fallback) {
        String v = body.get(key);
        return v == null || v.isBlank() ? fallback : v.trim();
    }

    /** baseUrl 等价判断：忽略首尾空白与结尾斜杠（endpoint() 本来也会去掉结尾斜杠） */
    static boolean sameBaseUrl(String a, String b) {
        String x = normalizeBase(a);
        String y = normalizeBase(b);
        return x.equals(y);
    }

    private static String normalizeBase(String s) {
        if (s == null) return "";
        String v = s.trim();
        while (v.endsWith("/")) v = v.substring(0, v.length() - 1);
        return v;
    }
}
