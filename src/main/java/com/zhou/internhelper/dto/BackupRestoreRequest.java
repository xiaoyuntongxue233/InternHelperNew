package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * P2-2 批 1：备份恢复的边界 DTO。
 * 备份文件可能很大，这里只校验 format/tables 两个必需字段，原样把 tables 交给
 * BackupService 做逐表 upsert，避免复制整份备份造成内存与语义偏差。
 */
public record BackupRestoreRequest(
        @NotBlank(message = "不是有效的备份文件") String format,
        @NotNull(message = "备份文件缺少 tables 数据") Map<String, Object> tables
) {
    public Map<String, Object> toPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("format", format);
        payload.put("tables", tables);
        return payload;
    }
}
