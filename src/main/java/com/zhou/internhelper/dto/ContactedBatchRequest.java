package com.zhou.internhelper.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** P2-2 批 2：批量标记已投请求体。 */
public record ContactedBatchRequest(
        @NotEmpty(message = "请提供 items")
        @Valid
        List<ContactedItem> items
) {
    /** 转成旧签名使用的 Map 列表，保持 Service 层逻辑零改动 */
    public List<Map<String, String>> toItems() {
        List<Map<String, String>> result = new ArrayList<>();
        for (ContactedItem item : items) {
            Map<String, String> map = new LinkedHashMap<>();
            if (item.id() != null) map.put("id", item.id());
            if (item.message() != null) map.put("message", item.message());
            if (item.success() != null) map.put("success", item.success());
            if (item.failReason() != null) map.put("failReason", item.failReason());
            result.add(map);
        }
        return result;
    }
}
