package com.zhou.internhelper.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * P2-2 批 3：导入 JSON 的边界 DTO。
 * 只约束「数组，或含 jobs 数组的对象」这一结构，逐条字段校验仍由 ImportService 负责。
 */
public record ImportRequest(@NotNull(message = "请求体不能为空") JsonNode payload) {

    @AssertTrue(message = "请求体需要是数组，或者包含 jobs 数组的对象")
    public boolean isValidShape() {
        return payload != null && (payload.isArray() || payload.path("jobs").isArray());
    }
}
