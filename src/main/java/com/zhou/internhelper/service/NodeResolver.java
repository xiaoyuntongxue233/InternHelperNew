package com.zhou.internhelper.service;

import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 定位本机 Node.js 可执行文件。
 *
 * <p>优先级：显式配置的 {@code app.node-path} → WorkBuddy 内置 Node（从 {@code user.home}
 * 动态扫描 versions 目录，不硬编码用户名与版本号）→ PATH 中的 {@code node}。</p>
 */
public final class NodeResolver {

    private NodeResolver() {}

    public static String resolve(String configuredNode) throws Exception {
        if (StringUtils.hasText(configuredNode) && Files.exists(Paths.get(configuredNode))) {
            return configuredNode;
        }
        for (String candidate : candidates()) {
            try {
                Process p = new ProcessBuilder(candidate, "--version")
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .start();
                if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0) {
                    return candidate;
                }
            } catch (Exception ignored) {
                // 试下一个候选
            }
        }
        throw new IllegalStateException("找不到 Node.js，请在 application.yml 配置 app.node-path");
    }

    /** 候选顺序：WorkBuddy 内置（版本号倒序，优先较新）→ PATH */
    static List<String> candidates() {
        List<String> list = new ArrayList<>();
        Path base = Paths.get(System.getProperty("user.home"), ".workbuddy", "binaries", "node", "versions");
        if (Files.isDirectory(base)) {
            try (var stream = Files.list(base)) {
                stream.filter(Files::isDirectory)
                        .map(v -> v.resolve("node.exe"))
                        .filter(Files::isRegularFile)
                        .map(Path::toString)
                        .sorted(Comparator.reverseOrder())
                        .forEach(list::add);
            } catch (Exception ignored) {
                // 目录不可读或枚举失败时跳过，走 PATH 兜底
            }
        }
        list.add("node");
        return list;
    }
}
