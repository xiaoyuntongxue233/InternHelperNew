package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** URL 主机白名单契约测试（C-1 / M-2） */
class SafeUrlValidatorTest {

    @Test
    void 拒绝本机与回环地址() {
        for (String u : List.of("http://127.0.0.1:11434/v1", "http://localhost:8080",
                "http://0.0.0.0/v1", "http://[::1]/v1")) {
            assertThrows(IllegalArgumentException.class,
                    () -> SafeUrlValidator.validateAiBaseUrl(u, List.of()), u);
        }
    }

    @Test
    void 拒绝私网链路本地与元数据地址() {
        for (String u : List.of("http://10.0.0.5/v1", "http://192.168.1.1/v1",
                "http://172.16.0.1/v1", "http://169.254.169.254/latest/meta-data",
                "http://metadata.google.internal/v1", "http://[fd00::1]/v1")) {
            assertThrows(IllegalArgumentException.class,
                    () -> SafeUrlValidator.validateAiBaseUrl(u, List.of()), u);
        }
    }

    @Test
    void 拒绝非http协议与缺主机() {
        assertThrows(IllegalArgumentException.class,
                () -> SafeUrlValidator.validateAiBaseUrl("file:///etc/passwd", List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> SafeUrlValidator.validateAiBaseUrl("http:///no-host", List.of()));
    }

    @Test
    void 公网地址通过() {
        String url = "https://api.deepseek.com/v1";
        assertEquals(url, SafeUrlValidator.validateAiBaseUrl(url, List.of()));
        assertDoesNotThrow(() -> SafeUrlValidator.validatePublicTarget("https://www.zhipin.com/job_detail/x"));
    }

    @Test
    void 白名单可放行可信内网主机() {
        String url = "http://192.168.1.50:11434/v1";
        assertEquals(url, SafeUrlValidator.validateAiBaseUrl(url, List.of("192.168.1.50")));
    }

    @Test
    void 白名单大小写与末尾点归一化() {
        String url = "http://LOCALHOST.:11434/v1";
        assertDoesNotThrow(() -> SafeUrlValidator.validateAiBaseUrl(url, List.of("localhost")));
    }

    @Test
    void 公网172段不应被误拒() {
        // N-1：RFC1918 只有 172.16–31，172.32+ 是公网
        String url = "http://172.32.1.10/v1/chat/completions";
        assertEquals(url, SafeUrlValidator.validateAiBaseUrl(url, List.of()));
        assertDoesNotThrow(() -> SafeUrlValidator.validatePublicTarget("https://172.32.1.10/job/1"));
    }

    @Test
    void 私网172段仍被拒绝() {
        for (String u : List.of("http://172.16.0.1/v1", "http://172.31.255.254/v1")) {
            assertThrows(IllegalArgumentException.class,
                    () -> SafeUrlValidator.validateAiBaseUrl(u, List.of()), u);
        }
    }

    @Test
    void fd与fc开头的域名不应被误判为内网() {
        // N-1：fc/fd 只应匹配 IPv6 ULA，不能误伤同名普通域名。
        // 直接测字面量判定（不依赖这些测试域名是否真实可解析）
        assertFalse(SafeUrlValidator.isBlockedLiteral("fdcdn.example.com"));
        assertFalse(SafeUrlValidator.isBlockedLiteral("fc-service.example.com"));
        assertTrue(SafeUrlValidator.isBlockedLiteral("fd00::1"), "IPv6 ULA 仍应拒绝");
        assertTrue(SafeUrlValidator.isBlockedLiteral("fc00::1"));
    }

    @Test
    void 零段域名不应被误判为内网() {
        assertFalse(SafeUrlValidator.isBlockedLiteral("0.example.com"));
        assertTrue(SafeUrlValidator.isBlockedLiteral("0.0.0.0"));
    }

    @Test
    void 网址取数同样拒绝内网() {
        assertThrows(IllegalArgumentException.class,
                () -> SafeUrlValidator.validatePublicTarget("http://169.254.169.254/latest/meta-data"));
        assertThrows(IllegalArgumentException.class,
                () -> SafeUrlValidator.validatePublicTarget("http://127.0.0.1:9200"));
    }

    @Test
    void 不可解析域名被拒绝() {
        assertThrows(IllegalArgumentException.class,
                () -> SafeUrlValidator.validateAiBaseUrl("http://this-host-does-not-exist.invalid/v1", List.of()));
    }
}
