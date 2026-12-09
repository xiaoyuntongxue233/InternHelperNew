package com.zhou.internhelper.controller;

import com.zhou.internhelper.dto.TemplatePreviewRequest;
import com.zhou.internhelper.dto.TemplateWriteRequest;
import com.zhou.internhelper.entity.CandidateProfile;
import com.zhou.internhelper.entity.Job;
import com.zhou.internhelper.repository.CandidateProfileRepository;
import com.zhou.internhelper.service.GreetingService;
import com.zhou.internhelper.service.GreetingTemplateService;
import com.zhou.internhelper.service.JobService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 用户自定义话术模板管理。内置模板只读，自定义模板可增删改与预览。 */
@RestController
@RequestMapping("/api/greeting-templates")
public class GreetingTemplateController {

    private final GreetingTemplateService templates;
    private final GreetingService greeting;
    private final JobService jobs;
    private final CandidateProfileRepository profiles;

    public GreetingTemplateController(GreetingTemplateService templates, GreetingService greeting,
                                      JobService jobs, CandidateProfileRepository profiles) {
        this.templates = templates;
        this.greeting = greeting;
        this.jobs = jobs;
        this.profiles = profiles;
    }

    @GetMapping
    public Map<String, Object> list() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templates", templates.list());
        List<String> slots = templates.allowedSlots().stream().sorted().toList();
        result.put("slots", slots);
        result.put("slotViews", templates.slotViews());
        return result;
    }

    /** P2-2 批 3：名称/内容长度由 DTO 校验，模板变量合法性仍由 Service 校验 */
    @PostMapping
    public GreetingTemplateService.TemplateView create(@Valid @RequestBody TemplateWriteRequest request) {
        GreetingTemplateService.TemplateView view = templates.create(request.name(), request.content());
        greeting.invalidateAll(); // U-01：模板变更使既有话术缓存失效
        return view;
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public GreetingTemplateService.TemplateView create(Map<String, Object> body) {
        GreetingTemplateService.TemplateView view = templates.create(text(body, "name"), text(body, "content"));
        greeting.invalidateAll();
        return view;
    }

    @PutMapping("/{code}")
    public GreetingTemplateService.TemplateView update(@PathVariable String code,
                                                       @Valid @RequestBody TemplateWriteRequest request) {
        GreetingTemplateService.TemplateView view = templates.update(code, request.name(), request.content());
        greeting.invalidateAll();
        return view;
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public GreetingTemplateService.TemplateView update(String code, Map<String, Object> body) {
        GreetingTemplateService.TemplateView view = templates.update(code, text(body, "name"), text(body, "content"));
        greeting.invalidateAll();
        return view;
    }

    @DeleteMapping("/{code}")
    public Map<String, Object> delete(@PathVariable String code) {
        templates.delete(code);
        greeting.invalidateAll();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        return result;
    }

    @PostMapping("/{code}/preview")
    public Map<String, Object> preview(@PathVariable String code,
                                       @Valid @RequestBody(required = false) TemplatePreviewRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (request != null && request.jobId() != null) {
            body.put("jobId", request.jobId());
        }
        return preview(code, body);
    }

    /** 兼容旧调用；不参与 MVC 映射 */
    public Map<String, Object> preview(String code, Map<String, Object> body) {
        Object rawJobId = body == null ? null : body.get("jobId");
        Job job;
        if (rawJobId == null) {
            job = new Job();
            job.setCompany("某公司");
            job.setTitle("Java开发实习生");
            job.setSkills("Java,SpringBoot,MySQL");
            job.setJdText("负责后端接口开发，要求熟悉 Java、SpringBoot、MySQL。实习 3 个月，每周 5 天。");
        } else {
            job = jobs.get(Long.valueOf(String.valueOf(rawJobId)));
        }
        CandidateProfile profile = profiles.findById(1L).orElse(null);
        var view = templates.preview(code, greeting.variablesFor(job, profile));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", view.code());
        result.put("name", view.name());
        result.put("rendered", view.content());
        return result;
    }

    private String text(Map<String, Object> body, String key) {
        if (body == null || body.get(key) == null) return "";
        return String.valueOf(body.get(key));
    }
}
