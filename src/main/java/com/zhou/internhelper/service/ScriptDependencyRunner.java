package com.zhou.internhelper.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * P1：启动时自检外部脚本依赖（脚本文件 + Node 可执行文件）。
 *
 * <p>默认只告警不阻断（脚本是「按网址取数 / 会话识别」的可选依赖，缺失时其它功能照常可用）；
 * 设置 {@code app.script-strict=true}（{@code SCRIPT_STRICT}）时任一依赖缺失即抛异常、启动失败。</p>
 */
@Component
public class ScriptDependencyRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ScriptDependencyRunner.class);

    private final String scriptDir;
    private final String configuredNode;
    private final boolean strict;

    public ScriptDependencyRunner(@Value("${app.script-dir:}") String scriptDir,
                                  @Value("${app.node-path:}") String configuredNode,
                                  @Value("${app.script-strict:false}") boolean strict) {
        this.scriptDir = scriptDir;
        this.configuredNode = configuredNode;
        this.strict = strict;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> problems = new ArrayList<>();

        for (String name : List.of(ScriptLocator.EXTRACT_SCRIPT, ScriptLocator.CHAT_STAGE_SCRIPT)) {
            Path p = ScriptLocator.resolve(scriptDir, name);
            if (!Files.isRegularFile(p)) {
                problems.add("缺少脚本 " + name + "：" + p);
            }
        }

        try {
            NodeResolver.resolve(configuredNode);
        } catch (Exception e) {
            problems.add("找不到 Node.js（可设置 NODE_EXE 指定路径）：" + e.getMessage());
        }

        String dir = org.springframework.util.StringUtils.hasText(scriptDir)
                ? scriptDir : ScriptLocator.DEFAULT_DIR;
        if (problems.isEmpty()) {
            log.info("外部脚本依赖自检通过：目录={}", dir);
            return;
        }

        String detail = String.join("；", problems);
        if (strict) {
            throw new IllegalStateException("外部脚本依赖自检失败（严格模式）：" + detail);
        }
        log.warn("外部脚本依赖自检未通过：{}。相关功能（按网址取数 / 会话识别）将不可用，"
                + "请设置 SCRIPT_DIR 指向脚本目录；如需强制校验请设 SCRIPT_STRICT=true", detail);
    }
}
