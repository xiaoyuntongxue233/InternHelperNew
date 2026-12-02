package com.zhou.internhelper.controller;

import com.zhou.internhelper.service.JobService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** 收藏数量，供导航栏角标使用 */
@RestController
@RequestMapping("/api/favorites")
public class FavoritesController {

    private final JobService jobService;

    public FavoritesController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping("/count")
    public Map<String, Object> count() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", jobService.countFavorites());
        return result;
    }
}
