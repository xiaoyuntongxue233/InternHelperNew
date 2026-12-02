package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 网页端按网址取数的任务契约测试：URL 校验、异步状态、成功/失败与并发上限。
 * 用子类替换 runScript，不依赖本机 Node / Edge 环境。
 */
class UrlExtractionServiceTest {

    private static class StubService extends UrlExtractionService {
        private final Map<String, Object> result;
        private final String failure;
        private final long sleepMs;
        private int calls;

        StubService(Map<String, Object> result) {
            this(result, null, 0);
        }

        StubService(String failure) {
            this(Map.of(), failure, 0);
        }

        StubService(Map<String, Object> result, String failure, long sleepMs) {
            super(12231, "", "");
            this.result = result;
            this.failure = failure;
            this.sleepMs = sleepMs;
        }

        @Override
        protected Map<String, Object> runScript(String url, Path out, Path shot, Path logFile) throws Exception {
            calls++;
            if (sleepMs > 0) Thread.sleep(sleepMs);
            if (failure != null) throw new IllegalStateException(failure);
            return result;
        }
    }

    private static Map<String, Object> okDraft() {
        return Map.of("draft", Map.of(
                "company", "测试科技有限公司",
                "title", "Java后端开发实习生",
                "warnings", List.of("示例提示")
        ));
    }

    private static UrlExtractionService.StatusResult waitFor(StubService service, String jobId) {
        for (int i = 0; i < 100; i++) {
            UrlExtractionService.StatusResult status = service.status(jobId);
            if (!"RUNNING".equals(status.status())) return status;
            try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        return service.status(jobId);
    }

    @Test
    void 非法网址被拒绝() {
        StubService service = new StubService(okDraft());
        assertThrows(IllegalArgumentException.class, () -> service.submit(null));
        assertThrows(IllegalArgumentException.class, () -> service.submit("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> service.submit("不是网址"));
        assertEquals(0, service.calls, "非法输入不应启动脚本");
    }

    @Test
    void 成功任务返回草稿与提示() {
        StubService service = new StubService(okDraft());
        var submitted = service.submit("https://www.zhipin.com/job_detail/x.html");
        assertNotNull(submitted.jobId());
        assertEquals("RUNNING", submitted.status());

        var status = waitFor(service, submitted.jobId());
        assertEquals("SUCCESS", status.status());
        assertEquals("测试科技有限公司", status.draft().get("company"));
        assertEquals("Java后端开发实习生", status.draft().get("title"));
        assertTrue(((List<?>) status.draft().get("warnings")).contains("示例提示"));
        assertEquals(1, service.calls);
    }

    @Test
    void 脚本失败写入任务状态而不抛给前端() {
        StubService service = new StubService("脚本失败：未登录");
        String jobId = service.submit("https://www.zhipin.com/job_detail/y.html").jobId();
        var status = waitFor(service, jobId);

        assertEquals("FAILED", status.status());
        assertTrue(status.message().contains("脚本失败"));
        assertNull(status.draft());
    }

    @Test
    void 未知任务编号返回明确错误() {
        StubService service = new StubService(okDraft());
        assertThrows(IllegalArgumentException.class, () -> service.status("not-exist"));
    }

    @Test
    void 成功任务回传原文与截图标记() {
        Map<String, Object> summary = new java.util.LinkedHashMap<>(okDraft());
        summary.put("text", "岗位正文：熟悉 Java、SpringBoot");
        summary.put("jdLocated", true);
        summary.put("screenshotReady", false);
        StubService service = new StubService(summary);
        String jobId = service.submit("https://www.zhipin.com/job_detail/z.html").jobId();
        var status = waitFor(service, jobId);

        assertEquals("SUCCESS", status.status());
        assertEquals("岗位正文：熟悉 Java、SpringBoot", status.pageText());
        assertTrue(status.jdLocated());
        assertFalse(status.screenshotReady());
    }

    @Test
    void 截图读取拒绝非法任务编号() {
        StubService service = new StubService(okDraft());
        assertNull(service.screenshot("not-hex"));
        assertNull(service.screenshot(""));
        assertNull(service.screenshot("0123456789abcdef0123456789abcdef"));
    }

    @Test
    void 同时最多两个取数任务() {
        StubService service = new StubService(okDraft(), null, 400);
        service.submit("https://www.zhipin.com/job_detail/a.html");
        service.submit("https://www.zhipin.com/job_detail/b.html");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.submit("https://www.zhipin.com/job_detail/c.html"));
        assertTrue(e.getMessage().contains("最多处理 2"));
    }

    @Test
    void 抽取失败原因回传到状态() {
        Map<String, Object> result = new java.util.HashMap<>(okDraft());
        result.put("extractError", "API Key 余额不足，请充值或更换 Key");
        StubService service = new StubService(result);
        String jobId = service.submit("https://www.zhipin.com/job_detail/x.html").jobId();
        UrlExtractionService.StatusResult status = waitFor(service, jobId);
        assertEquals("SUCCESS", status.status());
        assertEquals("API Key 余额不足，请充值或更换 Key", status.extractError());
    }

    @Test
    void 无抽取失败时错误字段为空() {
        StubService service = new StubService(okDraft());
        String jobId = service.submit("https://www.zhipin.com/job_detail/y.html").jobId();
        UrlExtractionService.StatusResult status = waitFor(service, jobId);
        assertEquals("", status.extractError());
    }

    @Test
    void 内网与元数据地址在提交时被拒绝() {
        StubService service = new StubService(okDraft());
        for (String u : List.of("http://127.0.0.1:9200", "http://192.168.1.1/admin",
                "http://169.254.169.254/latest/meta-data", "http://localhost:8080")) {
            assertThrows(IllegalArgumentException.class, () -> service.submit(u), u);
        }
        assertEquals(0, service.calls, "内网地址不应启动脚本");
    }

    @Test
    void 最终落地URL为内网时服务端复核拒绝() {
        Map<String, Object> summary = new java.util.LinkedHashMap<>(okDraft());
        summary.put("finalUrl", "http://169.254.169.254/latest/meta-data");
        StubService service = new StubService(summary);
        String jobId = service.submit("https://www.zhipin.com/job_detail/x.html").jobId();
        var status = waitFor(service, jobId);
        assertEquals("FAILED", status.status(), "跳转到内网应判失败，不回显正文");
        assertNull(status.draft());
    }
}
