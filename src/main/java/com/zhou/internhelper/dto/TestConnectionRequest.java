package com.zhou.internhelper.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * P2-2 批 1：测试连接的边界 DTO。字段与前端请求体一致，Key 只在本次请求内存活、不落库。
 * 主机白名单与 Key 来源锁定仍由 SettingsController / SafeUrlValidator 负责。
 */
public record TestConnectionRequest(

        @Size(max = 512, message = "API Key 过长")
        String apiKey,

        @Pattern(regexp = "\\s*|\\s*https?://.+", message = "接口地址必须是 http(s) URL")
        @Size(max = 512, message = "接口地址过长")
        String baseUrl,

        @Size(max = 128, message = "模型名过长")
        String model,

        @Pattern(regexp = "\\d*", message = "超时时间必须为正整数")
        String timeoutMs
) {
}
