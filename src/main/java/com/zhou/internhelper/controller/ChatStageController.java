package com.zhou.internhelper.controller;

import com.zhou.internhelper.service.ChatStageSyncService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 会话阶段识别：先预览，人工确认后再写回 */
@RestController
@RequestMapping("/api/jobs/chat-stage")
public class ChatStageController {

    private final ChatStageSyncService sync;

    public ChatStageController(ChatStageSyncService sync) {
        this.sync = sync;
    }

    @PostMapping("/preview")
    public Map<String, Object> preview(@RequestBody Map<String, Object> body) {
        Object raw = body == null ? null : body.get("ids");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalArgumentException("请提供 ids 数组");
        }
        List<Long> ids = new ArrayList<>();
        for (Object item : list) {
            try {
                ids.add(Long.valueOf(String.valueOf(item)));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("ids 包含非法岗位 ID");
            }
        }
        var result = sync.submit(ids);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("taskId", result.taskId());
        map.put("status", result.status());
        map.put("ignored", result.ignored());
        return map;
    }

    @GetMapping("/{taskId}")
    public Map<String, Object> status(@PathVariable String taskId) {
        var result = sync.status(taskId);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("status", result.status());
        map.put("items", result.items());
        map.put("message", result.message());
        return map;
    }

    @PostMapping("/apply")
    public Map<String, Object> apply(@RequestBody Map<String, Object> body) {
        Object raw = body == null ? null : body.get("items");
        if (!(raw instanceof List<?> list)) {
            throw new IllegalArgumentException("请提供 items 数组");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) list;
        int updated = sync.apply(items);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("updated", updated);
        return map;
    }
}
