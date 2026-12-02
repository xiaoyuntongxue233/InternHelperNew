package com.zhou.internhelper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.JobRepository;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 从本机已登录 Edge 的会话中识别跟进阶段。
 *
 * <p>服务端只启动本地脚本并读取结果，不直接抓网站；脚本不发送消息、不绕验证码。
 * 结果先作为候选展示，必须由用户确认后才写回岗位。</p>
 */
@Service
public class ChatStageSyncService {

    private static final int MAX_JOBS = 10;
    private static final int MAX_RUNNING = 2;
    private static final int PROCESS_TIMEOUT_SEC = 180;
    private static final long KEEP_HOURS = 2;

    private final ObjectMapper mapper = new ObjectMapper();
    private final int port;
    private final String configuredNode;
    private final JobRepository jobRepository;
    private final JobService jobService;
    private final ConcurrentHashMap<String, JobState> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_RUNNING, r -> {
        Thread t = new Thread(r, "chat-stage-sync");
        t.setDaemon(true);
        return t;
    });

    public ChatStageSyncService(@Value("${server.port:12231}") int port,
                                @Value("${app.node-path:}") String configuredNode,
                                JobRepository jobRepository,
                                JobService jobService) {
        this.port = port;
        this.configuredNode = configuredNode;
        this.jobRepository = jobRepository;
        this.jobService = jobService;
    }

    public record SubmitResult(String taskId, String status, int ignored) {}

    public record StatusResult(String status, List<Map<String, Object>> items, String message) {}

    public static final class JobState {
        private volatile String status = "RUNNING";
        private volatile List<Map<String, Object>> items = List.of();
        private volatile String message = "";
        private final Instant updatedAt = Instant.now();

        public String status() { return status; }
        public List<Map<String, Object>> items() { return items; }
        public String message() { return message; }
        public Instant updatedAt() { return updatedAt; }

        synchronized void succeed(List<Map<String, Object>> items) {
            this.items = items == null ? List.of() : items;
            this.status = "SUCCESS";
            this.message = "";
        }

        synchronized void fail(String message) {
            this.message = message == null ? "未知错误" : message;
            this.status = "FAILED";
        }
    }

    public SubmitResult submit(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("请先选择岗位");
        }
        if (ids.size() > MAX_JOBS) {
            throw new IllegalArgumentException("单次最多同步 " + MAX_JOBS + " 个岗位");
        }
        prune();
        long running = jobs.values().stream().filter(s -> "RUNNING".equals(s.status())).count();
        if (running >= MAX_RUNNING) {
            throw new IllegalArgumentException("同时最多处理 " + MAX_RUNNING + " 个同步任务，请稍后再试");
        }
        List<Long> allowed = new ArrayList<>();
        int ignored = 0;
        for (Long id : ids) {
            var found = jobRepository.findByIdAndDeletedFalse(id);
            if (found.isEmpty()) { ignored++; continue; }
            String stage = jobService.normalizeStage(found.get().getStage());
            if ("INTERVIEW".equals(stage) || "CLOSED".equals(stage)) {
                ignored++;
                continue;
            }
            allowed.add(id);
        }
        if (allowed.isEmpty()) {
            throw new IllegalArgumentException("所选岗位均处于面试中/已结束，不参与同步");
        }
        String taskId = UUID.randomUUID().toString().replace("-", "");
        jobs.put(taskId, new JobState());
        executor.submit(() -> run(taskId, allowed));
        return new SubmitResult(taskId, "RUNNING", ignored);
    }

    public StatusResult status(String taskId) {
        if (!StringUtils.hasText(taskId)) {
            throw new IllegalArgumentException("任务编号不能为空");
        }
        JobState state = jobs.get(taskId);
        if (state == null) {
            throw new IllegalArgumentException("任务不存在或已过期，请重新提交");
        }
        return new StatusResult(state.status(), state.items(), state.message());
    }

    /** 用户确认后写回 stage；status 由 JobService 同步，nextFollowAt 保持不变 */
    public int apply(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (Map<String, Object> item : items) {
            if (item == null || !"true".equalsIgnoreCase(String.valueOf(item.get("apply")))) {
                continue;
            }
            try {
                Long id = Long.valueOf(String.valueOf(item.get("jobId")));
                String stage = String.valueOf(item.get("stage"));
                jobService.updateStage(id, stage);
                changed++;
            } catch (Exception ignored) {
                // 单条失败不影响其他确认项
            }
        }
        return changed;
    }

    private void prune() {
        Instant cutoff = Instant.now().minus(KEEP_HOURS, ChronoUnit.HOURS);
        jobs.entrySet().removeIf(e -> e.getValue().updatedAt().isBefore(cutoff));
    }

    private void run(String taskId, List<Long> ids) {
        JobState state = jobs.get(taskId);
        Path dir = null;
        try {
            dir = Paths.get(System.getProperty("java.io.tmpdir"), "intern-helper-chat-stage");
            Files.createDirectories(dir);
            Path jobsFile = dir.resolve(taskId + "-jobs.json");
            Path outFile = dir.resolve(taskId + "-result.json");
            Path logFile = dir.resolve(taskId + "-log.txt");
            List<Map<String, Object>> selected = new ArrayList<>();
            for (Long id : ids) {
                var found = jobRepository.findByIdAndDeletedFalse(id);
                if (found.isEmpty()) continue;
                Job job = found.get();
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", job.getId());
                row.put("company", job.getCompany());
                row.put("title", job.getTitle());
                selected.add(row);
            }
            mapper.writeValue(jobsFile.toFile(), selected);
            Map<String, Object> summary = runScript(jobsFile, outFile, logFile);
            Object raw = summary.get("items");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = raw instanceof List<?> list
                    ? (List<Map<String, Object>>) list : List.of();
            state.succeed(items);
        } catch (Exception e) {
            state.fail(e.getMessage());
        } finally {
            deleteQuietly(dir);
        }
    }

    /** 单独拆出，便于单测替换，不依赖 Node/Edge 环境 */
    protected Map<String, Object> runScript(Path jobsFile, Path outFile, Path logFile) throws Exception {
        String script = Paths.get(System.getProperty("user.dir"), "..", "打招呼脚本", "sync_chat_stage.mjs")
                .toAbsolutePath().normalize().toString();
        if (!Files.exists(Paths.get(script))) {
            throw new IllegalStateException("找不到本地会话识别脚本 sync_chat_stage.mjs");
        }
        List<String> command = new ArrayList<>(List.of(
                resolveNode(), script,
                "--jobs", jobsFile.toString(),
                "--out", outFile.toString(),
                "--start"
        ));
        ProcessBuilder pb = new ProcessBuilder(command)
                .directory(new File(System.getProperty("user.dir")))
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile());
        Process process = pb.start();
        boolean finished = process.waitFor(PROCESS_TIMEOUT_SEC, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("会话识别超时，请检查 Edge 是否需要手动验证");
        }
        if (process.exitValue() != 0) {
            throw new IllegalStateException("会话识别脚本执行失败：" + readTail(logFile, "无日志"));
        }
        if (!Files.exists(outFile)) {
            throw new IllegalStateException("会话识别脚本未产出结果文件：" + readTail(logFile, "无日志"));
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> summary = mapper.readValue(outFile.toFile(), Map.class);
        return summary;
    }

    private String resolveNode() throws Exception {
        return NodeResolver.resolve(configuredNode);
    }

    private static String readTail(Path log, String fallback) {
        if (log == null || !Files.exists(log)) return fallback;
        try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - 5);
            return String.join(" | ", lines.subList(from, lines.size()));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return;
        try (var stream = Files.list(dir)) {
            for (Path file : stream.toList()) {
                try { Files.deleteIfExists(file); } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
    }
}
