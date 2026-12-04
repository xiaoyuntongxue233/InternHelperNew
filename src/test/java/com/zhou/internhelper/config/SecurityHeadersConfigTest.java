package com.zhou.internhelper.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** M-1 Host/Origin 白名单契约测试 */
class SecurityHeadersConfigTest {

    @Test
    void 本机Host全部放行() {
        assertTrue(SecurityHeadersConfig.isAllowedHost("localhost"));
        assertTrue(SecurityHeadersConfig.isAllowedHost("127.0.0.1"));
        assertTrue(SecurityHeadersConfig.isAllowedHost("[::1]"));
        assertTrue(SecurityHeadersConfig.isAllowedHost("LOCALHOST."));
    }

    @Test
    void 攻击者域名被拒绝() {
        assertFalse(SecurityHeadersConfig.isAllowedHost("evil.com"));
        assertFalse(SecurityHeadersConfig.isAllowedHost("127.0.0.1.evil.com"));
        assertFalse(SecurityHeadersConfig.isAllowedHost(""));
        assertFalse(SecurityHeadersConfig.isAllowedHost(null));
    }

    @Test
    void 同源与无Origin放行() {
        assertTrue(SecurityHeadersConfig.isAllowedOrigin(null));
        assertTrue(SecurityHeadersConfig.isAllowedOrigin(""));
        assertTrue(SecurityHeadersConfig.isAllowedOrigin("http://localhost:12231"));
        assertTrue(SecurityHeadersConfig.isAllowedOrigin("http://127.0.0.1:12231"));
    }

    @Test
    void P3_3去掉unsafe_eval但保留unsafe_inline() {
        String csp = SecurityHeadersConfig.cspValue();
        assertFalse(csp.contains("unsafe-eval"), "P3-3 应去掉 unsafe-eval");
        assertTrue(csp.contains("'unsafe-inline'"), "去 inline 属于 P3.4，本阶段仍保留");
        assertTrue(csp.contains("default-src 'self'"));
    }

    @Test
    void 跨站Origin被拒绝() {
        assertFalse(SecurityHeadersConfig.isAllowedOrigin("http://evil.com"));
        assertFalse(SecurityHeadersConfig.isAllowedOrigin("http://localhost.evil.com"));
        assertFalse(SecurityHeadersConfig.isAllowedOrigin("not a url"));
    }
}
