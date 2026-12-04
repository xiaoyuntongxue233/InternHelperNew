package com.zhou.internhelper.dto;

import jakarta.validation.constraints.Size;

/**
 * P2-2 批 2：单条「标记已投」请求体。id 用 String 兼容历史前端把 ID 当字符串传的做法；
 * 前置长度校验与状态保护仍由 JobService 负责。
 */
public record ContactedItem(
        String id,
        @Size(max = 2000, message = "话术不能超过 2000 字") String message,
        String success,
        String failReason
) {
}
