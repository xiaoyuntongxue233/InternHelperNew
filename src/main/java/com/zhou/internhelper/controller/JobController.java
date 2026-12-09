package com.zhou.internhelper.controller;

import com.zhou.internhelper.dto.ContactedBatchRequest;
import com.zhou.internhelper.dto.ContactedItem;
import com.zhou.internhelper.dto.FavoriteRequest;
import com.zhou.internhelper.dto.FollowupRequest;
import com.zhou.internhelper.dto.GreetingSaveRequest;
import com.zhou.internhelper.dto.IdsRequest;
import com.zhou.internhelper.dto.SingleFavoriteRequest;
import com.zhou.internhelper.entity.GreetingVersion;
import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.JobRepository;
import com.zhou.internhelper.service.GreetingService;
import com.zhou.internhelper.service.GreetingVersionService;
import com.zhou.internhelper.service.JobService;
import com.zhou.internhelper.service.RegionCatalog;
import com.zhou.internhelper.service.SettingsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    /** 批量生成话术的条数上限：AI/HYBRID 受额度约束较严，RULE 是纯计算可放宽 */
    private static final int BATCH_LIMIT_AI = 10;
    private static final int BATCH_LIMIT_RULE = 30;
    private static final int BATCH_LIMIT_COMMON = 20;
    private static final java.util.Set<String> VALID_STATUSES =
            java.util.Set.of("NEW", "CONTACTED", "SKIPPED");

    private final JobService jobService;
    private final GreetingService greetingService;
    private final GreetingVersionService versionService;
    private final SettingsService settingsService;
    private final RegionCatalog regionCatalog;
    private final JobRepository jobRepository;

    public JobController(JobService jobService, GreetingService greetingService,
                         GreetingVersionService versionService, SettingsService settingsService,
                         RegionCatalog regionCatalog, JobRepository jobRepository) {
        this.jobService = jobService;
        this.greetingService = greetingService;
        this.versionService = versionService;
        this.settingsService = settingsService;
        this.regionCatalog = regionCatalog;
        this.jobRepository = jobRepository;
    }

    /** 游标/offset 分页 + 多条件筛选 + 排序 */
    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String status,
                                    @RequestParam(required = false) String province,
                                    @RequestParam(required = false) String city,
                                    @RequestParam(required = false) String district,
                                    @RequestParam(required = false) String category,
                                    @RequestParam(required = false) Boolean favorite,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) Long cursor,
                                    @RequestParam(required = false) Integer page,
                                    @RequestParam(required = false) String sort,
                                    @RequestParam(required = false) String order,
                                    @RequestParam(defaultValue = "15") int size) {
        return jobService.search(status, province, city, district, category, favorite,
                q, cursor, page, sort, order, size);
    }

    @GetMapping("/{id}")
    public Job detail(@PathVariable Long id) {
        return jobService.get(id);
    }

    @PostMapping
    public Job create(@RequestBody Job job) {
        return jobService.create(job);
    }

    /** 修改岗位 */
    @PutMapping("/{id}")
    public Job update(@PathVariable Long id, @RequestBody Job patch) {
        Job updated = jobService.update(id, patch);
        greetingService.invalidateJob(id); // U-01：岗位字段变了，旧话术缓存不再有效
        return updated;
    }

    /** 生成打招呼话术：生成即留痕一条草稿版本（不额外消耗 AI 额度）；force=true 显式重新生成、绕过缓存 */
    @GetMapping("/{id}/greeting")
    public Map<String, Object> greeting(@PathVariable Long id,
                                        @RequestParam(defaultValue = "false") boolean force) {
        Job job = jobService.get(id);
        GreetingService.Greeting g = greetingService.generate(job, null, null, force);
        appendVersion(job.getId(), g, force ? "REGENERATE" : "GENERATE");
        return greetingVo(job, g);
    }

    /** 话术草稿历史（按时间倒序，单岗位最多 20 条） */
    @GetMapping("/{id}/greetings")
    public List<GreetingVersion> greetingHistory(@PathVariable Long id) {
        jobService.get(id); // 软删岗位视为不存在
        return versionService.list(id);
    }

    /** 手动编辑保存为一条新版本 */
    /** P2-2 批 2：话术内容长度由 DTO 校验，版本留痕逻辑不变 */
    @PutMapping("/{id}/greeting")
    public Map<String, Object> saveGreeting(@PathVariable Long id,
                                            @Valid @RequestBody GreetingSaveRequest request) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("message", request.message());
        return saveGreeting(id, body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> saveGreeting(Long id, Map<String, String> body) {
        Job job = jobService.get(id);
        String message = body.get("message");
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("话术内容不能为空");
        }
        if (message.length() > 2000) {
            throw new IllegalArgumentException("话术不能超过 2000 字");
        }
        GreetingVersion v = new GreetingVersion();
        v.setJobId(id);
        v.setMessage(message);
        v.setEngine("EDIT");
        v.setSource("EDIT");
        versionService.save(v);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("saved", true);
        map.put("length", message.length());
        return map;
    }

    /** 记录一次投递（幂等：同岗位当天复用一条记录） */
    /** 收藏 / 取消收藏单个岗位 */
    @PostMapping("/{id}/favorite")
    public Job setFavorite(@PathVariable Long id, @Valid @RequestBody SingleFavoriteRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("favorite", request.favorite());
        return setFavorite(id, body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Job setFavorite(Long id, Map<String, Object> body) {
        boolean favorite = Boolean.parseBoolean(String.valueOf(body.get("favorite")));
        return jobService.setFavorite(id, favorite);
    }

    /** 批量收藏 / 取消收藏 */
    @PostMapping("/batch/favorite")
    public Map<String, Object> batchFavorite(@Valid @RequestBody FavoriteRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ids", request.ids());
        body.put("favorite", request.favorite());
        return batchFavorite(body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> batchFavorite(Map<String, Object> body) {
        Object raw = body.get("ids");
        if (!(raw instanceof List<?> list)) {
            throw new IllegalArgumentException("ids 必须是数组");
        }
        if (list.size() > 100) {
            throw new IllegalArgumentException("批量收藏单次最多 100 条");
        }
        List<Long> ids = new ArrayList<>();
        for (Object item : list) {
            try {
                ids.add(Long.valueOf(String.valueOf(item)));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("ids 包含非法岗位 ID");
            }
        }
        boolean favorite = Boolean.parseBoolean(String.valueOf(body.get("favorite")));
        int updated = jobService.batchSetFavorite(ids, favorite);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("updated", updated);
        return result;
    }

    /** 跟进看板：按阶段分组，前端直接渲染四列 */
    @GetMapping("/kanban")
    public Map<String, Object> kanban() {
        List<Job> jobs = jobService.kanbanJobs();
        Map<String, List<Job>> grouped = new LinkedHashMap<>();
        grouped.put("NEW", new ArrayList<>());
        grouped.put("CONTACTED", new ArrayList<>());
        grouped.put("INTERVIEW", new ArrayList<>());
        grouped.put("CLOSED", new ArrayList<>());
        for (Job job : jobs) {
            String stage = jobService.normalizeStage(job.getStage());
            grouped.computeIfAbsent(stage, k -> new ArrayList<>()).add(job);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("columns", grouped);
        result.put("total", jobs.size());
        result.put("today", LocalDate.now().toString());
        return result;
    }

    /** 更新跟进阶段与下次跟进日期 */
    @PostMapping("/{id}/followup")
    public Job updateFollowup(@PathVariable Long id, @Valid @RequestBody FollowupRequest request) {
        return updateFollowup(id, request.toBody());
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Job updateFollowup(Long id, Map<String, Object> body) {
        LocalDate nextFollowAt = null;
        Object raw = body.get("nextFollowAt");
        if (raw != null && !String.valueOf(raw).isBlank()) {
            try {
                nextFollowAt = LocalDate.parse(String.valueOf(raw).trim());
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("下次跟进日期格式应为 YYYY-MM-DD");
            }
        }
        return jobService.updateFollowup(id, String.valueOf(body.get("stage")), nextFollowAt);
    }

    @PostMapping("/{id}/contacted")
    public Map<String, Object> markContacted(@PathVariable Long id,
                                             @Valid @RequestBody(required = false) ContactedItem request) {
        Map<String, String> body = new LinkedHashMap<>();
        if (request != null) {
            putIfPresent(body, "message", request.message());
            putIfPresent(body, "success", request.success());
            putIfPresent(body, "failReason", request.failReason());
        }
        return markContacted(id, body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> markContacted(Long id, Map<String, String> body) {
        String message = body == null ? null : body.get("message");
        boolean success = body == null || body.get("success") == null || Boolean.parseBoolean(body.get("success"));
        String failReason = body == null ? null : body.get("failReason");
        return jobService.markContacted(id, message, success, failReason);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        jobService.delete(id);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("deleted", true);
        map.put("id", id);
        return map;
    }

    @GetMapping("/pending/list")
    public List<Job> pending() {
        return jobService.listPending();
    }

    // ==================== 批量操作 ====================

    /** 批量生成话术：AI/HYBRID ≤10 条，RULE ≤30 条；复用既有额度预留，不加事务（外部 IO） */
    @PostMapping("/batch/greeting")
    public Map<String, Object> batchGreeting(@Valid @RequestBody(required = false) IdsRequest request) {
        Map<String, List<Long>> body = new LinkedHashMap<>();
        if (request != null) {
            body.put("ids", request.ids());
        }
        return batchGreeting(body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> batchGreeting(Map<String, List<Long>> body) {
        List<Long> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("请提供 ids");
        }
        String engine = settingsService.snapshot().engine();
        boolean ai = "AI".equalsIgnoreCase(engine) || "HYBRID".equalsIgnoreCase(engine);
        int limit = ai ? BATCH_LIMIT_AI : BATCH_LIMIT_RULE;
        if (ids.size() > limit) {
            throw new IllegalArgumentException("批量生成" + (ai ? "在 AI 模式" : "在 RULE 模式")
                    + "最多 " + limit + " 条，当前 " + ids.size() + " 条");
        }

        Map<Long, Object> results = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        for (Long id : ids) {
            if (id == null) {
                errors.put("null", "岗位 ID 不能为空");
                continue;
            }
            try {
                Job job = jobService.get(id); // 软删岗位视为不存在
                GreetingService.Greeting g = greetingService.generate(job);
                appendVersion(job.getId(), g, "GENERATE");
                results.put(id, greetingVo(job, g));
            } catch (Exception e) {
                errors.put(String.valueOf(id), e.getMessage() == null ? "生成失败" : e.getMessage());
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("results", results);
        map.put("errors", errors);
        map.put("ai", ai);
        return map;
    }

    /**
     * 批量改状态的请求体。
     * 用 record 显式声明 List<Long>，避免 Map<String,Object> 下 Jackson 把整数推断为 Integer，
     * 导致遍历 for(Long id : ids) 时 ClassCastException（Integer cannot be cast to Long）。
     */
    public record BatchStatusRequest(
            @NotEmpty(message = "请提供 ids") List<@NotNull(message = "岗位 ID 不能为空") Long> ids,
            @NotBlank(message = "岗位状态不能为空")
            @Pattern(regexp = "NEW|CONTACTED|SKIPPED", message = "岗位状态只能是 NEW / CONTACTED / SKIPPED")
            String status
    ) {
    }

    /** 批量改状态：状态走白名单，逐条走 updateStatus（软删岗位视为不存在） */
    @PostMapping("/batch/status")
    public Map<String, Object> batchStatus(@Valid @RequestBody(required = false) BatchStatusRequest body) {
        List<Long> ids = body == null ? null : body.ids();
        String status = body == null ? null : body.status();
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("请提供 ids");
        }
        if (ids.size() > BATCH_LIMIT_COMMON) {
            throw new IllegalArgumentException("单次批量最多 " + BATCH_LIMIT_COMMON + " 条");
        }
        if (!VALID_STATUSES.contains(status)) {
            throw new IllegalArgumentException("岗位状态只能是 NEW / CONTACTED / SKIPPED");
        }
        int changed = 0;
        // 键统一用 ID 字符串：null 元素不能用 Long 作 Map key（否则 Jackson 序列化 null key 触发 500）
        Map<String, String> errors = new LinkedHashMap<>();
        for (Long id : ids) {
            if (id == null) {
                errors.put("null", "岗位 ID 不能为空");
                continue;
            }
            try {
                jobService.updateStatus(id, status);
                changed++;
            } catch (Exception e) {
                errors.put(String.valueOf(id), e.getMessage() == null ? "更新失败" : e.getMessage());
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("changed", changed);
        map.put("errors", errors);
        return map;
    }

    /** 批量软删：保留投递记录引用，单条失败不中断整批 */
    @PostMapping("/batch/delete")
    public Map<String, Object> batchDelete(@Valid @RequestBody(required = false) IdsRequest request) {
        Map<String, List<Long>> body = new LinkedHashMap<>();
        if (request != null) {
            body.put("ids", request.ids());
        }
        return batchDelete(body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> batchDelete(Map<String, List<Long>> body) {
        List<Long> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("请提供 ids");
        }
        if (ids.size() > BATCH_LIMIT_COMMON) {
            throw new IllegalArgumentException("单次批量最多 " + BATCH_LIMIT_COMMON + " 条");
        }
        int deleted = 0;
        Map<String, String> errors = new LinkedHashMap<>();
        for (Long id : ids) {
            if (id == null) {
                errors.put("null", "岗位 ID 不能为空");
                continue;
            }
            try {
                jobService.delete(id);
                deleted++;
            } catch (Exception e) {
                errors.put(String.valueOf(id), e.getMessage() == null ? "删除失败" : e.getMessage());
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("deleted", deleted);
        map.put("errors", errors);
        return map;
    }

    /** 批量标记已投：复用单条 markContacted（幂等 + 状态保护） */
    @Transactional
    @PostMapping("/batch/contacted")
    public Map<String, Object> batchContacted(@Valid @RequestBody ContactedBatchRequest request) {
        return batchContacted(request.toItems());
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> batchContacted(List<Map<String, String>> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("请提供 items");
        }
        if (items.size() > BATCH_LIMIT_COMMON) {
            throw new IllegalArgumentException("单次批量最多 " + BATCH_LIMIT_COMMON + " 条");
        }
        int marked = 0;
        // 键统一用原始 ID 字符串（便于前端定位、避免信息泄露的数组索引）；与 batch/status 一致
        Map<String, String> errors = new LinkedHashMap<>();
        for (Map<String, String> item : items) {
            String rawId = item == null ? null : item.get("id");
            try {
                if (rawId == null || rawId.isBlank()) {
                    errors.put(String.valueOf(rawId), "岗位 ID 不能为空");
                    continue;
                }
                Long id;
                try {
                    id = Long.valueOf(rawId);
                } catch (NumberFormatException nfe) {
                    errors.put(rawId, "岗位 ID 格式错误");
                    continue;
                }
                String message = item.get("message");
                // 前置长度校验：与话术保存接口及 message 列（2000）一致，避免落库时约束异常整批回滚
                if (message != null && message.length() > 2000) {
                    errors.put(rawId, "话术不能超过 2000 字");
                    continue;
                }
                boolean success = item.get("success") == null || Boolean.parseBoolean(item.get("success"));
                jobService.markContacted(id, message, success, item.get("failReason"));
                marked++;
            } catch (Exception e) {
                errors.put(String.valueOf(rawId), e.getMessage() == null ? "记录失败" : e.getMessage());
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("marked", marked);
        map.put("errors", errors);
        return map;
    }

    /** 省 → 市 的筛选项 */
    @GetMapping("/regions/tree")
    public List<Map<String, Object>> regionTree() {
        List<Map<String, Object>> result = new ArrayList<>();
        regionCatalog.tree().forEach((province, cities) -> {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("province", province);
            node.put("cities", cities);
            result.add(node);
        });
        return result;
    }

    /** 某市下真实存在的区县（从库里查） */
    @GetMapping("/regions/districts")
    public List<String> districts(@RequestParam String province, @RequestParam String city) {
        return jobRepository.findDistricts(province, city);
    }

    // ==================== 内部辅助 ====================

    private static void putIfPresent(Map<String, String> body, String key, String value) {
        if (value != null) {
            body.put(key, value);
        }
    }

    private void appendVersion(Long jobId, GreetingService.Greeting g, String source) {
        GreetingVersion v = new GreetingVersion();
        v.setJobId(jobId);
        v.setMessage(g.message());
        v.setEngine(g.engine());
        v.setTemplateId(g.templateId());
        v.setDirection(g.direction());
        v.setMonths(g.months());
        v.setDays(g.days());
        v.setSource(source);
        versionService.save(v);
    }

    private Map<String, Object> greetingVo(Job job, GreetingService.Greeting g) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jobId", job.getId());
        map.put("company", job.getCompany());
        map.put("title", job.getTitle());
        map.put("message", g.message());
        map.put("direction", g.direction());
        map.put("months", g.months());
        map.put("days", g.days());
        map.put("length", g.message().length());
        map.put("advice", g.advice());
        map.put("engine", g.engine());
        map.put("templateId", g.templateId());
        map.put("warnings", g.warnings());
        map.put("quotaExceeded", g.quotaExceeded());
        return map;
    }
}
