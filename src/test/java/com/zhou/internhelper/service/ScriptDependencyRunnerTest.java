package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** P1：启动自检的严格/宽松语义测试，不依赖真实 Node 与脚本目录。 */
class ScriptDependencyRunnerTest {

    @TempDir
    Path tempDir;

    @Test
    void 宽松模式缺依赖只告警不抛异常() {
        // 空目录：两个脚本都缺；configuredNode 为空 -> 兜底 PATH 探测，即使找不到也不抛
        ScriptDependencyRunner runner = new ScriptDependencyRunner(tempDir.toString(), "", false);
        assertDoesNotThrow(() -> runner.run(new DefaultApplicationArguments()));
    }

    @Test
    void 严格模式缺依赖直接抛异常() {
        ScriptDependencyRunner runner = new ScriptDependencyRunner(tempDir.toString(), "", true);
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> runner.run(new DefaultApplicationArguments()));
        assertTrue(e.getMessage().contains("严格模式"), e.getMessage());
        assertTrue(e.getMessage().contains("extract_job.mjs"), e.getMessage());
    }

    @Test
    void 脚本齐全时严格模式仅校验Node() throws Exception {
        Files.writeString(tempDir.resolve(ScriptLocator.EXTRACT_SCRIPT), "// stub");
        Files.writeString(tempDir.resolve(ScriptLocator.CHAT_STAGE_SCRIPT), "// stub");
        ScriptDependencyRunner runner = new ScriptDependencyRunner(tempDir.toString(), "", true);
        // Node 是否存在取决于环境；只断言：若通过则信息里不再含脚本缺失
        try {
            runner.run(new DefaultApplicationArguments());
        } catch (IllegalStateException e) {
            assertFalse(e.getMessage().contains("缺少脚本"), e.getMessage());
        }
    }
}
