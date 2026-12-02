package com.zhou.internhelper.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * URL 主机安全校验（C-1 / M-2）。
 *
 * <p>只校验「是不是合法 URL 字符串」不足以防 SSRF，关键是「指向哪里」。
 * 本工具拒绝字面量内网/回环/链路本地/元数据地址，并在 DNS 解析后二次校验，
 * 防止域名 rebinding 到内网。可信内网地址（如内网 Ollama/LocalAI）须显式列入
 * allowedHosts 白名单，不放开全部内网。</p>
 *
 * <p>字面量判定必须按字节/地址族精确匹配（N-1）：RFC1918 的 172 段只有 16–31，
 * 172.32+ 是公网；fc/fd 只应匹配 IPv6 ULA，不能误伤 fdcdn.example.com 这类域名。</p>
 */
public final class SafeUrlValidator {

    private SafeUrlValidator() {}

    private static final Set<String> BLOCKED_EXACT = Set.of(
            "localhost", "0.0.0.0", "::1", "::",
            "metadata.google.internal", "instance-data"
    );

    private static final String IPV4_LITERAL = "\\d{1,3}(\\.\\d{1,3}){3}";

    /**
     * 校验 AI Base URL：http/https + 公网主机（或显式白名单）。
     *
     * @param raw          待校验地址
     * @param allowedHosts 可信内网主机白名单（小写主机名，可为空）
     * @return 去掉首尾空白的原地址
     */
    public static String validateAiBaseUrl(String raw, Collection<String> allowedHosts) {
        URI uri = parse(raw, "接口地址");
        String host = normalizeHost(uri.getHost());
        assertPublic(host, allowedHosts, "接口地址");
        return raw.trim();
    }

    /** 校验按网址取数的目标：岗位链接通常允许公网任意站点，同样拒绝内网/本机/元数据 */
    public static void validatePublicTarget(String raw) {
        validatePublicTarget(raw, List.of());
    }

    /** 带白名单的版本，便于测试内网模型兼容场景 */
    public static void validatePublicTarget(String raw, Collection<String> allowedHosts) {
        URI uri = parse(raw, "岗位链接");
        String host = normalizeHost(uri.getHost());
        assertPublic(host, allowedHosts, "岗位链接");
    }

    /**
     * 精确判断字面量主机是否属于内网/保留地址（N-1）。
     * IPv4 按字节判断，避免 `startsWith("172.")` 误拒公网 172.32+；
     * IPv6 ULA 只在含 ':' 时判断，避免误伤 fc/fd 开头的域名。
     */
    static boolean isBlockedLiteral(String host) {
        if (BLOCKED_EXACT.contains(host)) return true;

        if (host.matches(IPV4_LITERAL)) {
            String[] p = host.split("\\.");
            int a = Integer.parseInt(p[0]);
            int b = Integer.parseInt(p[1]);
            int c = Integer.parseInt(p[2]);
            int d = Integer.parseInt(p[3]);
            // 非法 IPv4 字面量（如 999.999.999.999）直接拒绝
            if (a > 255 || b > 255 || c > 255 || d > 255) return true;
            if (a == 127 || a == 10 || a == 0) return true;       // 回环 / 私网 / 保留
            if (a == 192 && b == 168) return true;                 // 私网
            if (a == 172 && b >= 16 && b <= 31) return true;       // 仅 172.16–31 是私网
            if (a == 169 && b == 254) return true;                 // 链路本地（云元数据）
            if (a == 100 && b >= 64 && b <= 127) return true;      // CGNAT
            if (a >= 224) return true;                             // 组播及保留
            return false;
        }

        if (host.contains(":")) {
            // IPv6 ULA / 链路本地 / 未指定 / IPv4-mapped 回环等
            return host.startsWith("fc") || host.startsWith("fd")
                    || host.startsWith("fe80:") || host.startsWith("::");
        }
        return false; // 普通域名：先放行，由下面的 DNS 解析复核
    }

    private static URI parse(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(label + "格式错误");
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException(label + "必须是 http 或 https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException(label + "缺少主机名");
        }
        return uri;
    }

    private static void assertPublic(String host, Collection<String> allowedHosts, String label) {
        if (allowedHosts != null && allowedHosts.stream()
                .map(SafeUrlValidator::normalizeHost).anyMatch(host::equals)) {
            return; // 显式白名单放行
        }
        if (isBlockedLiteral(host)) {
            throw new IllegalArgumentException(label + "不允许指向内网、链路本地或元数据地址");
        }
        // DNS rebinding 防护：解析出的每个 IP 都必须是公网地址
        try {
            for (InetAddress addr : InetAddress.getAllByName(host)) {
                if (addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                        || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress()) {
                    throw new IllegalArgumentException(label + "解析到内网地址，已拒绝");
                }
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(label + "无法解析主机名");
        }
    }

    private static String normalizeHost(String host) {
        if (host == null) return null;
        String h = host.trim().toLowerCase(Locale.ROOT);
        while (h.startsWith("[")) h = h.substring(1);
        while (h.endsWith("]")) h = h.substring(0, h.length() - 1);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h;
    }
}
