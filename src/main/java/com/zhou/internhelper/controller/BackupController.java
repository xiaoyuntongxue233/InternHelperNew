package com.zhou.internhelper.controller;

import com.zhou.internhelper.service.BackupService;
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

    @PostMapping("/restore")
    public Map<String, Object> restore(@RequestBody Map<String, Object> payload) {
        return backup.restore(payload);
    }
}
