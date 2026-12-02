package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 备份恢复 SQL 契约测试（P0）：
 * app_setting 必须真覆盖，否则清空过的 BYO Key 无法从备份找回。
 * 用 JdbcTemplate 子类捕获 batchUpdate 的 SQL，不依赖真实数据库。
 */
class BackupRestoreSqlTest {

    /** 捕获 batchUpdate(sql, batch) 的 SQL 与参数 */
    private static final class CaptureJdbc extends JdbcTemplate {
        final List<String> sqls = new ArrayList<>();
        final List<Object[]> args = new ArrayList<>();

        @Override
        public int[] batchUpdate(String sql, List<Object[]> batchArgs) {
            sqls.add(sql);
            if (!batchArgs.isEmpty()) args.add(batchArgs.get(0));
            return new int[batchArgs.size()];
        }
    }

    private Map<String, Object> payloadWithSetting(String key, String value) {
        Map<String, Object> settingRow = new LinkedHashMap<>();
        settingRow.put("setting_key", key);
        settingRow.put("setting_value", value);
        settingRow.put("updated_at", "2026-11-30T12:00:00");

        Map<String, Object> tables = new LinkedHashMap<>();
        tables.put("app_setting", List.of(settingRow));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("format", BackupService.FORMAT);
        payload.put("tables", tables);
        return payload;
    }

    @Test
    void appSetting恢复sql真覆盖value与updatedAt() {
        CaptureJdbc jdbc = new CaptureJdbc();
        BackupService service = new BackupService(jdbc);

        service.restore(payloadWithSetting("ai.byo-api-key", "enc:v1:ciphertext"));

        assertTrue(jdbc.sqls.isEmpty() == false, "应有 batchUpdate 调用");
        String sql = jdbc.sqls.stream().filter(s -> s.contains("app_setting")).findFirst().orElse("");
        assertTrue(sql.contains("on duplicate key update setting_value=VALUES(setting_value)"),
                "setting_value 必须真覆盖，实际 SQL：" + sql);
        assertTrue(sql.contains("updated_at=VALUES(updated_at)"));
        assertFalse(sql.contains("setting_key=setting_key"), "不能再是 no-op");
    }

    @Test
    void appSetting恢复传入原密文不被改写() {
        CaptureJdbc jdbc = new CaptureJdbc();
        BackupService service = new BackupService(jdbc);
        String cipherText = "enc:v1:abcdefghijklmnop";

        service.restore(payloadWithSetting("ai.byo-api-key", cipherText));

        assertEquals(cipherText, jdbc.args.get(0)[1], "密文必须原样写回（第 2 列 setting_value）");
    }

    @Test
    void 恢复响应说明区分appSetting与其他表() {
        CaptureJdbc jdbc = new CaptureJdbc();
        BackupService service = new BackupService(jdbc);

        Map<String, Object> result = service.restore(payloadWithSetting("ui.theme", "dark"));

        String note = (String) result.get("note");
        assertTrue(note.contains("app_setting"));
        assertTrue(note.contains("覆盖"));
        assertTrue(note.contains("不覆盖"), "其余表仍需声明不覆盖");
    }
}
