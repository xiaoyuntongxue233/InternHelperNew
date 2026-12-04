package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

/** P2-2 批 3：会话阶段确认写回请求体；items 内部字段由 Service 逐条校验。 */
public record ChatStageApplyRequest(
        @NotEmpty(message = "请提供 items 数组")
        List<@NotNull(message = "items 不能包含空元素") Map<String, Object>> items
) {
}
