package com.zhou.internhelper.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * P2-2 批 1：设置保存的边界 DTO。
 *
 * <p>只做边界格式校验（枚举、长度、URL 形态）；主机白名单、空串防误清、clearApiKey
 * 清空语义等业务规则仍由 SettingsService.validatePatch/update 负责（纵深防御，不删）。</p>
 *
 * <p>字段与前端 collect() 的短名一一对应；未提交的字段为 null，不写入 patch。</p>
 */
public class SettingsPatchRequest {

    @Pattern(regexp = "(?i)(RULE|AI|HYBRID)", message = "生成模式只能是 RULE / AI / HYBRID")
    private String engine;

    @Size(max = 128, message = "模板名过长")
    private String template;

    @Pattern(regexp = "(?i)(true|false)", message = "自动回退只能是 true / false")
    private String autoFallback;

    @Pattern(regexp = "(?i)(PLATFORM|BYO)", message = "Key 来源只能是 PLATFORM / BYO")
    private String keySource;

    /** 空串表示不改；非空必须是 http(s) URL（主机白名单由 Service 校验） */
    @Pattern(regexp = "\\s*|\\s*https?://.+", message = "接口地址必须是 http(s) URL")
    @Size(max = 512, message = "接口地址过长")
    private String baseUrl;

    @Size(max = 128, message = "模型名过长")
    private String model;

    /** 留空 = 不修改；显式清空请用 clearApiKey=true（Service 层保证） */
    @Size(max = 512, message = "API Key 过长")
    private String apiKey;

    @Pattern(regexp = "(?i)(true|false)", message = "clearApiKey 只能是 true / false")
    private String clearApiKey;

    @Pattern(regexp = "(?i)(grass|blue|dark|coffee)", message = "主题只能是 grass / blue / dark / coffee")
    private String theme;

    @Pattern(regexp = "(?i)(true|false)", message = "系统主题跟随只能是 true / false")
    private String followSystemTheme;

    @Pattern(regexp = "\\d*", message = "超时时间必须为正整数")
    private String timeoutMs;

    @Pattern(regexp = "\\d*", message = "最大 token 数必须为正整数")
    private String maxTokens;

    @Pattern(regexp = "-?\\d*([.]\\d+)?", message = "单价必须是数字")
    private String priceInputPer1m;

    @Pattern(regexp = "-?\\d*([.]\\d+)?", message = "单价必须是数字")
    private String priceInputCacheHitPer1m;

    @Pattern(regexp = "-?\\d*([.]\\d+)?", message = "单价必须是数字")
    private String priceInputCacheMissPer1m;

    @Pattern(regexp = "-?\\d*([.]\\d+)?", message = "单价必须是数字")
    private String priceOutputPer1m;

    /** 兼容旧调用方直接传数据库全名（如 ai.base-url）；未知键仍交回 Service 校验 */
    private final Map<String, Object> extras = new LinkedHashMap<>();

    @JsonAnySetter
    public void setExtra(String key, Object value) {
        if (key != null && value != null) {
            extras.put(key, value);
        }
    }

    /** 仅提交过的字段进入 patch，避免 null 覆盖既有设置 */
    public Map<String, Object> toPatch() {
        Map<String, Object> patch = new LinkedHashMap<>(extras);
        put(patch, "engine", engine);
        put(patch, "template", template);
        put(patch, "autoFallback", autoFallback);
        put(patch, "keySource", keySource);
        put(patch, "baseUrl", baseUrl);
        put(patch, "model", model);
        put(patch, "apiKey", apiKey);
        put(patch, "clearApiKey", clearApiKey);
        put(patch, "theme", theme);
        put(patch, "followSystemTheme", followSystemTheme);
        put(patch, "timeoutMs", timeoutMs);
        put(patch, "maxTokens", maxTokens);
        put(patch, "priceInputPer1m", priceInputPer1m);
        put(patch, "priceInputCacheHitPer1m", priceInputCacheHitPer1m);
        put(patch, "priceInputCacheMissPer1m", priceInputCacheMissPer1m);
        put(patch, "priceOutputPer1m", priceOutputPer1m);
        return patch;
    }

    private static void put(Map<String, Object> patch, String key, String value) {
        if (value != null) {
            patch.put(key, value);
        }
    }

    public String getEngine() { return engine; }
    public void setEngine(String engine) { this.engine = engine; }
    public String getTemplate() { return template; }
    public void setTemplate(String template) { this.template = template; }
    public String getAutoFallback() { return autoFallback; }
    public void setAutoFallback(String autoFallback) { this.autoFallback = autoFallback; }
    public String getKeySource() { return keySource; }
    public void setKeySource(String keySource) { this.keySource = keySource; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getClearApiKey() { return clearApiKey; }
    public void setClearApiKey(String clearApiKey) { this.clearApiKey = clearApiKey; }
    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = theme; }
    public String getFollowSystemTheme() { return followSystemTheme; }
    public void setFollowSystemTheme(String followSystemTheme) { this.followSystemTheme = followSystemTheme; }
    public String getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(String timeoutMs) { this.timeoutMs = timeoutMs; }
    public String getMaxTokens() { return maxTokens; }
    public void setMaxTokens(String maxTokens) { this.maxTokens = maxTokens; }
    public String getPriceInputPer1m() { return priceInputPer1m; }
    public void setPriceInputPer1m(String priceInputPer1m) { this.priceInputPer1m = priceInputPer1m; }
    public String getPriceInputCacheHitPer1m() { return priceInputCacheHitPer1m; }
    public void setPriceInputCacheHitPer1m(String priceInputCacheHitPer1m) { this.priceInputCacheHitPer1m = priceInputCacheHitPer1m; }
    public String getPriceInputCacheMissPer1m() { return priceInputCacheMissPer1m; }
    public void setPriceInputCacheMissPer1m(String priceInputCacheMissPer1m) { this.priceInputCacheMissPer1m = priceInputCacheMissPer1m; }
    public String getPriceOutputPer1m() { return priceOutputPer1m; }
    public void setPriceOutputPer1m(String priceOutputPer1m) { this.priceOutputPer1m = priceOutputPer1m; }
}
