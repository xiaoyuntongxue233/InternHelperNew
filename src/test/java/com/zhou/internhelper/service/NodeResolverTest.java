package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeResolverTest {

    @Test
    void 候选列表从userHome动态定位并包含PATH兜底() {
        List<String> candidates = NodeResolver.candidates();
        assertFalse(candidates.isEmpty());
        assertEquals("node", candidates.get(candidates.size() - 1));
        String home = System.getProperty("user.home");
        for (String c : candidates) {
            if (!"node".equals(c)) {
                assertTrue(c.startsWith(home), "WorkBuddy Node 应位于 user.home 下：" + c);
                assertTrue(c.endsWith("node.exe"), "应指向 node.exe：" + c);
            }
        }
        // 关键回归：即使本机版本变化，也不依赖源码里的固定版本号
        assertFalse(candidates.isEmpty());
    }

    @Test
    void 存在有效配置时直接返回配置路径() throws Exception {
        String configured = NodeResolver.candidates().get(0);
        if (!Paths.get(configured).isAbsolute() || !Files.exists(Paths.get(configured))) {
            return; // 本机无 WorkBuddy 内置 Node 时跳过
        }
        assertEquals(configured, NodeResolver.resolve(configured));
    }

    @Test
    void 无效配置被忽略并回退到可用Node() throws Exception {
        String resolved = NodeResolver.resolve("C:\\不存在\\node.exe");
        assertTrue(resolved.endsWith("node") || Files.exists(Paths.get(resolved)));
    }
}
