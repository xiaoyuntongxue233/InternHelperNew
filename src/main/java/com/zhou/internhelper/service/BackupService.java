package com.zhou.internhelper.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 逻辑备份：把核心业务表导出为 JSON，恢复时按主键 upsert。
 *
 * <p>恢复语义：app_setting（KV 配置，含加密后的 BYO Key）按 setting_key 覆盖，
 * 以便从备份中找回被改动的设置；其余业务表仅补回备份中缺失的行，
 * 不覆盖已存在记录，也不删除备份之后新增的数据，避免二次数据丢失。
 * 因此「API Key 被清空」可用清空前的备份直接恢复；备份文件必须私密保存。</p>
 */
@Service
public class BackupService {

    public static final String FORMAT = "intern-helper-backup";
    public static final String VERSION = "1.0";

    private record TableSpec(String name, List<String> columns, String duplicateUpdate) {}

    private static final List<TableSpec> TABLES = List.of(
            new TableSpec("candidate_profile", List.of(
                    "id", "name", "school_full", "school_short", "major", "grade", "degree",
                    "skills", "evidence", "min_months", "max_months", "days_per_week",
                    "start_from", "ai_agent_ok", "style", "min_len", "max_len"), "id=id"),
            new TableSpec("greeting_rule", List.of(
                    "id", "pattern", "skill_clause", "direction", "priority", "enabled", "created_at"), "id=id"),
            new TableSpec("greeting_template", List.of(
                    "id", "code", "name", "content", "source", "enabled", "created_at", "updated_at"), "id=id"),
            new TableSpec("import_batch", List.of(
                    "id", "source", "channel", "received", "added", "skipped", "invalid", "created_at"), "id=id"),
            new TableSpec("job", List.of(
                    "id", "company", "title", "title_hash", "deleted", "province", "city", "district",
                    "raw_location", "salary", "salary_type", "salary_min", "salary_max", "url", "skills",
                    "jd_text", "months", "days",                     "daily_min", "daily_max", "status", "category",
                    "stage", "next_follow_at", "favorite", "favorite_at", "created_at", "updated_at"), "id=id"),
            new TableSpec("job_location", List.of(
                    "id", "job_id", "province", "city", "district", "sort_order"), "id=id"),
            new TableSpec("application_record", List.of(
                    "id", "job_id", "company", "title", "message", "success", "fail_reason", "sent_at"), "id=id"),
            new TableSpec("greeting_version", List.of(
                    "id", "job_id", "message", "engine", "template_id", "direction", "months", "days",
                    "source", "created_at"), "id=id"),
            new TableSpec("ai_usage", List.of(
                    "id", "user_key", "job_id", "template_id", "mode", "prompt_tokens",
                    "cache_hit_tokens", "completion_tokens", "cost_cny", "prompt_version", "created_at"), "id=id"),
            // app_setting 必须真覆盖：设置项以 setting_key 为主键，
            // 之前 "setting_key=setting_key" 是 no-op，导致备份恢复补不回被清空的 BYO Key。
            new TableSpec("app_setting", List.of(
                    "setting_key", "setting_value", "updated_at"),
                    "setting_value=VALUES(setting_value), updated_at=VALUES(updated_at)")
    );

    private final JdbcTemplate jdbc;

    public BackupService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> export() {
        Map<String, Object> tables = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (TableSpec spec : TABLES) {
            List<Map<String, Object>> rows = jdbc.queryForList("select * from " + spec.name());
            tables.put(spec.name(), rows);
            counts.put(spec.name(), rows.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("format", FORMAT);
        result.put("version", VERSION);
        result.put("appVersion", "0.14.3");
        result.put("exportedAt", LocalDateTime.now().toString());
        result.put("counts", counts);
        result.put("tables", tables);
        return result;
    }

    @Transactional
    public Map<String, Object> restore(Map<String, Object> payload) {
        if (payload == null || !FORMAT.equals(payload.get("format"))) {
            throw new IllegalArgumentException("不是有效的实习投递助手备份文件");
        }
        Object rawTables = payload.get("tables");
        if (!(rawTables instanceof Map<?, ?> tables)) {
            throw new IllegalArgumentException("备份文件缺少 tables 数据");
        }
        Map<String, Integer> restored = new LinkedHashMap<>();
        for (TableSpec spec : TABLES) {
            Object rawRows = tables.get(spec.name());
            if (!(rawRows instanceof List<?> rows)) {
                continue;
            }
            String sql = "insert into " + spec.name() + " (" + String.join(",", spec.columns())
                    + ") values (" + String.join(",", spec.columns().stream().map(c -> "?").toList())
                    + ") on duplicate key update " + spec.duplicateUpdate();
            List<Object[]> batch = new ArrayList<>();
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> map)) {
                    continue;
                }
                Object[] args = new Object[spec.columns().size()];
                for (int i = 0; i < args.length; i++) {
                    args[i] = convert(spec.columns().get(i), map.get(spec.columns().get(i)));
                }
                batch.add(args);
            }
            if (!batch.isEmpty()) {
                jdbc.batchUpdate(sql, batch);
            }
            restored.put(spec.name(), batch.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("restored", restored);
        result.put("note", "app_setting（含 API Key 配置）按设置项覆盖恢复；其余表仅补回备份中缺失的行，不覆盖已存在数据，也不会删除备份之后新增的数据。");
        return result;
    }

    private Object convert(String column, Object value) {
        if (value == null) {
            return null;
        }
        if ("next_follow_at".equals(column)) {
            if (value instanceof LocalDate d) return d;
            if (value instanceof LocalDateTime d) return d.toLocalDate();
            if (value instanceof Number n) return java.sql.Timestamp.valueOf(java.time.Instant
                    .ofEpochMilli(n.longValue()).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()).toLocalDateTime().toLocalDate();
            try { return LocalDate.parse(String.valueOf(value)); } catch (Exception ignored) { return null; }
        }
        if (isDateTimeColumn(column)) {
            if (value instanceof LocalDateTime d) return d;
            if (value instanceof java.sql.Timestamp t) return t.toLocalDateTime();
            if (value instanceof Number n) return java.sql.Timestamp.valueOf(java.time.Instant
                    .ofEpochMilli(n.longValue()).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()).toLocalDateTime();
            try { return LocalDateTime.parse(String.valueOf(value)); } catch (Exception ignored) { return null; }
        }
        return value;
    }

    private boolean isDateTimeColumn(String column) {
        return "created_at".equals(column) || "updated_at".equals(column)
                || "sent_at".equals(column);
    }
}
