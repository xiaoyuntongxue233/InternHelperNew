package com.zhou.internhelper.controller;

import com.zhou.internhelper.dto.BackupRestoreRequest;
import com.zhou.internhelper.service.BackupService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 本机数据备份与恢复。无鉴权，仅用于本机工具。 */
@RestController
@RequestMapping("/api/backup")
public class BackupController {

    private final BackupService backup;

    public BackupController(BackupService backup) {
        this.backup = backup;
    }

    @GetMapping
    public Map<String, Object> export() {
        return backup.export();
    }

    /** P2-2 批 1：只校验备份文件必备字段，逐表恢复语义仍在 Service */
    @PostMapping("/restore")
    public Map<String, Object> restore(@Valid @RequestBody BackupRestoreRequest request) {
        return restore(request.toPayload());
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> restore(Map<String, Object> payload) {
        return backup.restore(payload);
    }
}
