package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** P2-2 批 2：手动保存话术请求体。 */
public record GreetingSaveRequest(
        @NotBlank(message = "话术内容不能为空")
        @Size(max = 2000, message = "话术不能超过 2000 字")
        String message
) {
}
