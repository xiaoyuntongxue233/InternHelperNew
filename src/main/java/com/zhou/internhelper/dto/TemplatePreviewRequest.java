package com.zhou.internhelper.dto;

import jakarta.validation.constraints.Positive;

/** P2-2 批 3：模板预览请求体；jobId 为空时用示例岗位。 */
public record TemplatePreviewRequest(
        @Positive(message = "岗位 ID 必须为正数") Long jobId
) {
}
