package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** P1：脚本目录解析与缺失提示的契约测试，不依赖真实脚本目录。 */
class ScriptLocatorTest {

    @TempDir
    Path tempDir;

    @Test
    void 绝对路径直接使用() {
        Path p = ScriptLocator.resolve(tempDir.toString(), ScriptLocator.EXTRACT_SCRIPT);
        assertEquals(tempDir.resolve(ScriptLocator.EXTRACT_SCRIPT).normalize(), p);
    }

    @Test
    void 空配置回退默认目录() {
        Path p = ScriptLocator.resolve("", ScriptLocator.CHAT_STAGE_SCRIPT);
        // normalize() 会消解 ".."，因此校验解析后的绝对路径以默认目录名 + 脚本名结尾
        assertTrue(p.isAbsolute(), "实际：" + p);
        assertTrue(p.toString().replace('\\', '/').endsWith("打招呼脚本/sync_chat_stage.mjs"),
                "实际：" + p);
    }

    @Test
    void 脚本存在时返回路径() throws Exception {
        Files.writeString(tempDir.resolve(ScriptLocator.EXTRACT_SCRIPT), "// stub");
        Path p = ScriptLocator.require(tempDir.toString(), ScriptLocator.EXTRACT_SCRIPT);
        assertTrue(Files.isRegularFile(p));
    }

    @Test
    void 脚本缺失时提示设置SCRIPT_DIR() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> ScriptLocator.require(tempDir.toString(), "not-exist.mjs"));
        assertTrue(e.getMessage().contains("SCRIPT_DIR"), e.getMessage());
        assertTrue(e.getMessage().contains("not-exist.mjs"), e.getMessage());
    }
}
