package com.zhou.internhelper.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** P2-2 批 2：批量收藏请求体。 */
public record FavoriteRequest(
        @NotEmpty(message = "请提供 ids")
        List<@NotNull(message = "岗位 ID 不能为空") Long> ids,
        Boolean favorite
) {
}
