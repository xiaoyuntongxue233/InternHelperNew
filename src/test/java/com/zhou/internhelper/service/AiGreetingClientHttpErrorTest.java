package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HTTP 4xx 友好提示映射测试。
 * friendlyHttpError 为私有纯函数，用反射直测，避免依赖真实网络。
 */
class AiGreetingClientHttpErrorTest {

    private static String friendly(int status) throws Exception {
        Method m = AiGreetingClient.class.getDeclaredMethod("friendlyHttpError", int.class);
        m.setAccessible(true);
        return (String) m.invoke(null, status);
    }

    @Test
    void 常见状态码映射为可读提示() throws Exception {
        assertTrue(friendly(402).contains("余额不足"));
        assertTrue(friendly(401).contains("不正确"));
        assertTrue(friendly(403).contains("不正确"));
        assertTrue(friendly(429).contains("频繁"));
        assertTrue(friendly(400).contains("HTTP 400"));
    }

    @Test
    void 提示中不含上游原始JSON片段() throws Exception {
        for (int code : new int[]{400, 401, 402, 403, 429}) {
            String message = friendly(code);
            assertFalse(message.contains("{"), "不应含 JSON：" + message);
            assertFalse(message.contains("request_id"), "不应含 request_id：" + message);
            assertFalse(message.contains("Insufficient Balance"), "不应含上游原文：" + message);
        }
    }
}
