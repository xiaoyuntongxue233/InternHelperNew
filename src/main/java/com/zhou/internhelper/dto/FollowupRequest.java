package com.zhou.internhelper.dto;

import jakarta.validation.constraints.Pattern;

import java.util.LinkedHashMap;
import java.util.Map;

/** P2-2 批 2：跟进阶段更新请求体；日期格式只做形态校验，解析仍在 Controller。 */
public record FollowupRequest(
        String stage,
        @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "下次跟进日期格式应为 YYYY-MM-DD")
        String nextFollowAt
) {
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("stage", stage);
        body.put("nextFollowAt", nextFollowAt);
        return body;
    }
}
