package com.zhou.internhelper.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * 最小安全响应头集 + Host/Origin 白名单。
 *
 * <p>不引入 Spring Security / 鉴权；CSP 特意兼容内联脚本（本项目 HTML 仍有内联
 * script/style 与 onclick，严格策略会让页面失效），目标是阻止外部源加载。
 * P3-3 已去掉 unsafe-eval（公共 api() 抽到 /app.js）；彻底去 unsafe-inline 单列 P3.4。</p>
 *
 * <p>M-1：绑定回环只限制网络可达性，挡不住 DNS rebinding——恶意网页把域名重解析到
 * 127.0.0.1 后即与本机同源。因此增加 Host 白名单（rebinding 后 Host 是攻击者域名）
 * 与 Origin 校验（跨站写请求一律拒绝），对纯本机访问零影响。</p>
 */
@Configuration
public class SecurityHeadersConfig implements WebMvcConfigurer {

    private static final Set<String> ALLOWED_HOSTS = Set.of("localhost", "127.0.0.1", "::1");

    /** P3-3：去掉 unsafe-eval；unsafe-inline 留到 P3.4 单独处理（供单测锁定） */
    static String cspValue() {
        return "default-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'";
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                // M-1：Host 头白名单，挡住 DNS rebinding
                String host = request.getServerName() == null ? "" : request.getServerName().toLowerCase(Locale.ROOT);
                if (!isAllowedHost(host)) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    return false;
                }
                // Origin 校验：跨站请求一律拒绝（同源或无 Origin 放行）
                String origin = request.getHeader("Origin");
                if (origin != null && !origin.isBlank() && !isAllowedOrigin(origin)) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    return false;
                }

                response.setHeader("X-Content-Type-Options", "nosniff");
                response.setHeader("X-Frame-Options", "DENY");
                response.setHeader("Referrer-Policy", "no-referrer");
                response.setHeader("Cache-Control", "no-store");
                response.setHeader("Content-Security-Policy", cspValue());
                return true;
            }
        });
    }

    /** Host 是否在白名单（供单测直接调用，包级可见） */
    static boolean isAllowedHost(String host) {
        if (host == null || host.isBlank()) return false;
        String h = host.trim().toLowerCase(Locale.ROOT);
        while (h.startsWith("[")) h = h.substring(1);
        while (h.endsWith("]")) h = h.substring(0, h.length() - 1);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return ALLOWED_HOSTS.contains(h);
    }

    /** Origin 是否可信（同源或无 Origin 放行） */
    static boolean isAllowedOrigin(String origin) {
        if (origin == null || origin.isBlank()) return true;
        try {
            URI u = URI.create(origin.trim());
            return isAllowedHost(u.getHost());
        } catch (Exception e) {
            return false;
        }
    }
}
