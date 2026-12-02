package com.zhou.internhelper.service;

import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * P1：统一解析外部脚本目录，消除 UrlExtractionService / ChatStageSyncService 里的路径硬编码。
 *
 * <p>{@code scriptDir} 来自 {@code app.script-dir}（环境变量 {@code SCRIPT_DIR}）：
 * 绝对路径直接使用；相对路径基于进程工作目录（{@code user.dir}）。目录为空时回退默认值
 * {@code ../打招呼脚本}，保持与旧版本一致的行为。</p>
 */
public final class ScriptLocator {

    public static final String DEFAULT_DIR = "../打招呼脚本";
    public static final String EXTRACT_SCRIPT = "extract_job.mjs";
    public static final String CHAT_STAGE_SCRIPT = "sync_chat_stage.mjs";

    private ScriptLocator() {}

    /** 解析脚本绝对路径；空配置用默认目录。 */
    public static Path resolve(String scriptDir, String scriptName) {
        String dir = StringUtils.hasText(scriptDir) ? scriptDir.trim() : DEFAULT_DIR;
        return Paths.get(dir).resolve(scriptName).toAbsolutePath().normalize();
    }

    /** 校验脚本文件存在，缺失时给出可执行的修复提示。 */
    public static Path require(String scriptDir, String scriptName) {
        Path p = resolve(scriptDir, scriptName);
        if (!Files.isRegularFile(p)) {
            throw new IllegalStateException("找不到脚本 " + scriptName + "：" + p
                    + "。请设置 SCRIPT_DIR 指向脚本目录（默认 ../打招呼脚本）");
        }
        return p;
    }
}
