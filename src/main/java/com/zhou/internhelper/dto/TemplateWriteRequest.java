package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** P2-2 批 3：自定义话术模板写入请求体。模板变量合法性仍由 Service 校验。 */
public record TemplateWriteRequest(
        @NotBlank(message = "模板名称不能为空")
        @Size(max = 64, message = "模板名称过长")
        String name,

        @NotBlank(message = "模板内容不能为空")
        @Size(max = 1000, message = "模板内容过长")
        String content
) {
}
