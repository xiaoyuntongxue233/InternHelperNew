package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.CandidateProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * U-01：话术生成结果短期缓存（仅进程内，不落库、重启失效）。
 *
 * <p>只用于 AI / HYBRID 模式省模型调用与额度；RULE 是确定性渲染，无需缓存。
 * 键覆盖：岗位 ID、引擎、模板、个人资料哈希、promptVersion、Key 来源与风格。
 * 任一相关实体更新时由调用方显式失效（invalidateJob / clear）。</p>
 */
@Component
public class GreetingCache {

    private static final String SEP = "\u001f";

    private record Entry(GreetingService.Greeting greeting, Instant expiresAt) {
        boolean alive(Instant now) {
            return expiresAt.isAfter(now);
        }
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final long ttlMillis;

    @Autowired
    public GreetingCache(@Value("${app.greeting-cache-ttl-minutes:30}") long ttlMinutes) {
        this.ttlMillis = Math.max(1, ttlMinutes) * 60_000L;
    }

    /** 供单测使用的固定 TTL 构造 */
    GreetingCache(long ttlMinutes, boolean testOnly) {
        this.ttlMillis = Math.max(1, ttlMinutes) * 60_000L;
    }

    /**
     * 构造缓存键。调用方传入所有会影响生成结果的维度；缺一不可，否则会出现串味。
     */
    public String key(Long jobId, String engine, String templateId, String profileHash,
                      String promptVersion, String keySource, String style) {
        String raw = String.join(SEP,
                String.valueOf(jobId),
                nz(engine), nz(templateId), nz(profileHash),
                nz(promptVersion), nz(keySource), nz(style));
        return sha256(raw);
    }

    /** 个人资料哈希：只取会影响事实回填的字段，排除 id / 时间戳等元数据 */
    public String profileHash(CandidateProfile p) {
        if (p == null) {
            return "none";
        }
        String raw = String.join(SEP,
                nz(p.getName()), nz(p.getSchoolFull()), nz(p.getSchoolShort()), nz(p.getMajor()),
                nz(p.getGrade()), nz(p.getDegree()), nz(p.getSkills()), nz(p.getEvidence()),
                String.valueOf(p.getMinMonths()), String.valueOf(p.getMaxMonths()),
                String.valueOf(p.getDaysPerWeek()), nz(p.getStartFrom()),
                String.valueOf(p.getAiAgentOk()), nz(p.getStyle()),
                String.valueOf(p.getMinLen()), String.valueOf(p.getMaxLen()));
        return sha256(raw);
    }

    public Optional<GreetingService.Greeting> get(String key) {
        Entry e = entries.get(key);
        if (e == null) {
            return Optional.empty();
        }
        if (!e.alive(Instant.now())) {
            entries.remove(key, e);
            return Optional.empty();
        }
        return Optional.of(e.greeting());
    }

    public void put(String key, GreetingService.Greeting greeting) {
        entries.put(key, new Entry(greeting, Instant.now().plusMillis(ttlMillis)));
    }

    /**
     * 岗位失效：岗位编辑 / 重新导入后调用。
     * 键是 SHA-256 摘要、无法按 jobId 前缀反查，因此与 clear() 等价做全量失效；
     * 本机单机使用、TTL 短、条目有限，全清简单可靠且不会留下旧话术。
     */
    public void invalidateJob(Long jobId) {
        entries.clear();
    }

    /** 全量失效：资料 / 模板 / 规则 / 设置变更后调用 */
    public void clear() {
        entries.clear();
    }

    int size() {
        return entries.size();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String sha256(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
