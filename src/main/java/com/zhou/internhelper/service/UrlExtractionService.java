package com.zhou.internhelper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 网页端「贴网址自动取数」的异步任务。
 *
 * <p>服务端不抓网页：只启动本机已登录的 Edge 脚本去取正文，再复用 /api/jobs/extract 做抽取。
 * 安全验证页会等待用户在本机手动处理，脚本不绕验证码。</p>
 */
@Service
public class UrlExtractionService {

    private static final Logger log = LoggerFactory.getLogger(UrlExtractionService.class);
    private static final Pattern URL_ONLY = Pattern.compile("(?i)^https?://\\S+$");
    private static final int MAX_RUNNING = 2;
    private static final int PROCESS_TIMEOUT_SEC = 180;
    private static final long KEEP_HOURS = 2;

    private final ObjectMapper mapper = new ObjectMapper();
    private final int port;
    private final String configuredNode;
    private final ConcurrentHashMap<String, JobState> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_RUNNING, r -> {
        Thread t = new Thread(r, "url-extract");
        t.setDaemon(true);
        return t;
    });

    public UrlExtractionService(@Value("${server.port:12231}") int port,
                                @Value("${app.node-path:}") String configuredNode) {
        this.port = port;
        this.configuredNode = configuredNode;
    }

    public record SubmitResult(String jobId, String status) {
    }

    public record StatusResult(String status, Map<String, Object> draft, String message,
                               String pageText, boolean jdLocated, boolean screenshotReady,
                               String extractError) {
    }

    /** 任务状态可变对象：写入在线程池，读取在 HTTP 线程，全部 volatile + synchronized */
    public static final class JobState {
        private volatile String status = "RUNNING";
        private volatile Map<String, Object> draft;
        private volatile String message = "";
        private volatile String pageText = "";
        private volatile boolean jdLocated = false;
        private volatile boolean screenshotReady = false;
        private volatile String extractError = "";
        private final Instant updatedAt = Instant.now();

        public String status() { return status; }
        public Map<String, Object> draft() { return draft; }
        public String message() { return message; }
        public String pageText() { return pageText; }
        public boolean jdLocated() { return jdLocated; }
        public boolean screenshotReady() { return screenshotReady; }
        public String extractError() { return extractError; }
        public Instant updatedAt() { return updatedAt; }

        synchronized void succeed(Map<String, Object> draft, String pageText,
                                  boolean jdLocated, boolean screenshotReady, String extractError) {
            this.draft = draft;
            this.pageText = pageText == null ? "" : pageText;
            this.jdLocated = jdLocated;
            this.screenshotReady = screenshotReady;
            this.extractError = extractError == null ? "" : extractError;
            this.status = "SUCCESS";
            this.message = "";
        }

        synchronized void fail(String message) {
            this.message = message == null ? "未知错误" : message;
            this.status = "FAILED";
        }
    }

    public SubmitResult submit(String url) {
        if (!StringUtils.hasText(url) || !URL_ONLY.matcher(url.trim()).matches()) {
            throw new IllegalArgumentException("请提供 http/https 开头的岗位链接");
        }
        // M-2：只校验格式不够，拒绝内网/本机/元数据地址，防止借浏览器登录态探测内网
        SafeUrlValidator.validatePublicTarget(url.trim());
        prune();
        long running = jobs.values().stream().filter(s -> "RUNNING".equals(s.status())).count();
        if (running >= MAX_RUNNING) {
            throw new IllegalArgumentException("同时最多处理 " + MAX_RUNNING + " 个网址任务，请稍后再试");
        }
        String jobId = UUID.randomUUID().toString().replace("-", "");
        jobs.put(jobId, new JobState());
        executor.submit(() -> run(jobId, url.trim()));
        return new SubmitResult(jobId, "RUNNING");
    }

    public StatusResult status(String jobId) {
        if (!StringUtils.hasText(jobId)) {
            throw new IllegalArgumentException("任务编号不能为空");
        }
        JobState state = jobs.get(jobId);
        if (state == null) {
            throw new IllegalArgumentException("任务不存在或已过期，请重新提交");
        }
        return new StatusResult(state.status(), state.draft(), state.message(),
                state.pageText(), state.jdLocated(), state.screenshotReady(), state.extractError());
    }

    private void prune() {
        Instant cutoff = Instant.now().minus(KEEP_HOURS, ChronoUnit.HOURS);
        jobs.entrySet().removeIf(e -> {
            JobState s = e.getValue();
            if (s.updatedAt().isBefore(cutoff)) {
                if (s.screenshotReady()) {
                    deleteQuietly(Paths.get(System.getProperty("java.io.tmpdir"),
                            "intern-helper-url-extract", e.getKey() + ".png"));
                }
                return true;
            }
            return false;
        });
    }

    private void run(String jobId, String url) {
        JobState state = jobs.get(jobId);
        Path dir = Paths.get(System.getProperty("java.io.tmpdir"), "intern-helper-url-extract");
        Path out = null;
        Path shot = null;
        Path logFile = null;
        try {
            Files.createDirectories(dir);
            out = dir.resolve(jobId + ".json");
            shot = dir.resolve(jobId + ".png");
            logFile = dir.resolve(jobId + ".log");
            Map<String, Object> summary = runScript(url, out, shot, logFile);
            // M-2 服务端复核：脚本回传的最终落地 URL 必须仍是公网地址，
            // 防止脚本层校验被绕过（如脚本版本过旧）后内网页面内容被回显
            Object finalUrl = summary.get("finalUrl");
            if (finalUrl instanceof String && !((String) finalUrl).isBlank()) {
                SafeUrlValidator.validatePublicTarget((String) finalUrl);
            }
            Object raw = summary.get("draft");
            @SuppressWarnings("unchecked")
            Map<String, Object> draft = raw instanceof Map<?, ?> ? (Map<String, Object>) raw : Map.of();
            Object rawText = summary.get("text");
            boolean jdLocated = Boolean.TRUE.equals(summary.get("jdLocated"));
            boolean screenshotReady = Boolean.TRUE.equals(summary.get("screenshotReady"));
            Object rawError = summary.get("extractError");
            state.succeed(draft, rawText instanceof String ? (String) rawText : "",
                    jdLocated, screenshotReady, rawError instanceof String ? (String) rawError : "");
        } catch (Exception e) {
            log.warn("网址抽取任务 {} 失败：{}", jobId, e.getMessage());
            state.fail(readTail(logFile, e.getMessage()));
        } finally {
            deleteQuietly(out);
            deleteQuietly(logFile);
            // 兜底截图保留至任务过期（prune），其余情况立即删除
            if (!state.screenshotReady()) deleteQuietly(shot);
        }
    }

    /** 读取兜底截图；仅当任务存在、已生成截图且未过期时返回字节，否则返回 null */
    public byte[] screenshot(String jobId) {
        if (!StringUtils.hasText(jobId) || !jobId.matches("[a-f0-9]{32}")) return null;
        JobState state = jobs.get(jobId);
        if (state == null || !state.screenshotReady()) return null;
        Path shot = Paths.get(System.getProperty("java.io.tmpdir"), "intern-helper-url-extract", jobId + ".png");
        if (!Files.exists(shot)) return null;
        try {
            return Files.readAllBytes(shot);
        } catch (Exception e) {
            log.warn("读取兜底截图 {} 失败：{}", jobId, e.getMessage());
            return null;
        }
    }

    /**
     * 真正启动本机脚本。单独拆出来是为了单测能用子类替换，不依赖 Node/Edge 环境。
     */
    protected Map<String, Object> runScript(String url, Path out, Path shot, Path logFile) throws Exception {
        String script = Paths.get(System.getProperty("user.dir"), "..", "打招呼脚本", "extract_job.mjs")
                .toAbsolutePath().normalize().toString();
        if (!Files.exists(Paths.get(script))) {
            throw new IllegalStateException("找不到本地取数脚本 extract_job.mjs");
        }
        String node = resolveNode();
        String api = "http://127.0.0.1:" + port + "/api/jobs/extract";
        List<String> command = new ArrayList<>(List.of(
                node, script,
                "--url", url,
                "--start",
                "--api", api,
                "--out", out.toString(),
                "--screenshot", shot.toString(),
                "--wait", "150"
        ));

        ProcessBuilder pb = new ProcessBuilder(command)
                .directory(new File(System.getProperty("user.dir")))
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile());
        Process process = pb.start();
        boolean finished = process.waitFor(PROCESS_TIMEOUT_SEC, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("取数超时（" + PROCESS_TIMEOUT_SEC + " 秒），请检查 Edge 窗口是否需要手动验证");
        }
        if (process.exitValue() != 0) {
            throw new IllegalStateException("取数脚本执行失败：" + readTail(logFile, "无日志"));
        }
        if (!Files.exists(out)) {
            throw new IllegalStateException("取数脚本未产出草稿文件：" + readTail(logFile, "无日志"));
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> summary = mapper.readValue(out.toFile(), Map.class);
        return summary;
    }

    private String resolveNode() throws Exception {
        return NodeResolver.resolve(configuredNode);
    }

    private static String readTail(Path log, String fallback) {
        if (log == null || !Files.exists(log)) {
            return fallback;
        }
        try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - 5);
            return String.join(" | ", lines.subList(from, lines.size()));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try { Files.deleteIfExists(path); } catch (Exception ignored) { }
    }
}
