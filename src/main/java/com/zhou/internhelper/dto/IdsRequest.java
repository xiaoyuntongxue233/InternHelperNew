package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** P2-2 批 2：批量岗位操作的公共请求体，只校验「非空 ID 列表」这一边界条件。 */
public record IdsRequest(
        @NotEmpty(message = "请提供 ids")
        List<@NotNull(message = "岗位 ID 不能为空") Long> ids
) {
}
