package com.zhou.internhelper.service;

import com.zhou.internhelper.entity.GreetingTemplate;
import com.zhou.internhelper.repository.GreetingTemplateRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 内置 + 用户自定义话术模板。内置模板从 classpath 加载，自定义模板存数据库。 */
@Service
public class GreetingTemplateService {

    private static final Logger log = LoggerFactory.getLogger(GreetingTemplateService.class);

    private static final String DEFAULT_CONCISE =
            "您好，我是{{school}}{{grade}}{{degreeLabel}}{{majorClause}}。本人{{skillClause}}{{aiPart}}本人可连续实习至少{{months}}个月，每周{{days}}天{{startFromClause}}。希望收到您的回复。";
    private static final String DEFAULT_FORMAL =
            "您好！我是{{school}}{{grade}}{{degreeLabel}}{{majorClause}}。本人{{skillClause}}{{aiPart}}目前可保证连续实习{{months}}个月、每周出勤{{days}}天{{startFromClause}}。期待您的回复，感谢！";

    private static final Pattern SLOT = Pattern.compile("\\{\\{\\s*([a-zA-Z][a-zA-Z0-9]*)\\s*\\}\\}");
    private static final Pattern LITERAL_SCHEDULE = Pattern.compile("\\d+\\s*(?:个月|天)");
    private static final Set<String> ALLOWED_SLOTS = Set.of(
            "school", "schoolFull", "schoolShort", "grade", "degreeLabel", "degree",
            "major", "majorClause", "nameClause", "skillClause", "direction",
            "profileSkills", "profileEvidence", "jobSkills",
            "months", "days", "startFrom", "startFromClause",
            "company", "title", "rawLocation", "jdText",
            "aiPart", "aiAgentOk");
    private static final Set<String> IDENTITY_SLOTS = Set.of("school", "schoolFull", "schoolShort");

    /** 变量展示元数据：变量名 -> [中文名, 解释]，供设置页下拉栏展示与搜索 */
    private static final Map<String, String[]> SLOT_META = new LinkedHashMap<>();
    static {
        SLOT_META.put("school", new String[]{"学校名称", "个人资料学校（优先简称/全称），用于开头自我介绍"});
        SLOT_META.put("schoolFull", new String[]{"学校全称", "个人资料中的学校完整名称"});
        SLOT_META.put("schoolShort", new String[]{"学校简称", "个人资料中的学校缩写名称"});
        SLOT_META.put("grade", new String[]{"年级", "如「2026届」「大三」"});
        SLOT_META.put("degreeLabel", new String[]{"学历（中文）", "如「本科」「硕士」，带身份表述"});
        SLOT_META.put("degree", new String[]{"学历（原始值）", "个人资料里的学历字段原值"});
        SLOT_META.put("major", new String[]{"专业", "个人资料中的专业名称（纯文本）"});
        SLOT_META.put("majorClause", new String[]{"专业短语", "已排版为「，XX专业」，可直接接在学校后"});
        SLOT_META.put("nameClause", new String[]{"姓名短语", "已排版为「，姓名」，可放在自我介绍后"});
        SLOT_META.put("skillClause", new String[]{"技能话术", "按岗位与个人资料自动匹配的技能描述句"});
        SLOT_META.put("direction", new String[]{"求职方向", "如「通用 Java 方向」，由话术规则匹配得出"});
        SLOT_META.put("profileSkills", new String[]{"个人技能", "个人资料中的技能原文（长文本，慎用）"});
        SLOT_META.put("profileEvidence", new String[]{"个人经历证据", "个人资料中的项目/经历证据（长文本，慎用）"});
        SLOT_META.put("jobSkills", new String[]{"岗位技能", "当前岗位要求的技能原文"});
        SLOT_META.put("months", new String[]{"实习月数", "综合岗位与资料约束后的可实习月数（数字）"});
        SLOT_META.put("days", new String[]{"每周天数", "每周可出勤天数（数字）"});
        SLOT_META.put("startFrom", new String[]{"到岗时间", "个人资料中的可到岗时间原文"});
        SLOT_META.put("startFromClause", new String[]{"到岗短语", "已排版为「，X月X日即可到岗」"});
        SLOT_META.put("company", new String[]{"公司名称", "当前岗位的公司名称"});
        SLOT_META.put("title", new String[]{"岗位名称", "当前岗位的职位标题"});
        SLOT_META.put("rawLocation", new String[]{"工作地点", "岗位的原始地点文本（省市区拼接）"});
        SLOT_META.put("jdText", new String[]{"职位描述", "当前岗位 JD 正文，最多 1000 字（长文本，慎用）"});
        SLOT_META.put("aiPart", new String[]{"AI 能力片段", "是否允许 AI 时自动附加的能力说明片段"});
        SLOT_META.put("aiAgentOk", new String[]{"允许AI智能体", "个人资料是否允许 AI 智能体，输出 true/false"});
    }

    private final Map<String, Template> builtins = new LinkedHashMap<>();
    private final GreetingTemplateRepository repository;

    public GreetingTemplateService(GreetingTemplateRepository repository) {
        this.repository = repository;
        load();
    }

    @PostConstruct
    public void load() {
        builtins.clear();
        builtins.put("concise", loadBuiltin("concise", "templates/greeting-concise.txt", DEFAULT_CONCISE));
        builtins.put("formal", loadBuiltin("formal", "templates/greeting-formal.txt", DEFAULT_FORMAL));
    }

    private Template loadBuiltin(String id, String path, String fallback) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            return new Template(id, text);
        } catch (IOException e) {
            log.warn("读取内置模板 {} 失败，使用内置兜底文本：{}", path, e.getMessage());
            return new Template(id, fallback);
        }
    }

    /** 模板列表：内置只读，自定义可编辑 */
    public List<TemplateView> list() {
        List<TemplateView> views = new ArrayList<>();
        views.add(new TemplateView("concise", "简洁", builtins.get("concise").content(), "BUILTIN", false, true));
        views.add(new TemplateView("formal", "正式", builtins.get("formal").content(), "BUILTIN", false, true));
        views.add(new TemplateView("free", "AI自由生成", "", "BUILTIN", false, true));
        if (repository != null) {
            for (GreetingTemplate entity : repository.findByEnabledTrueOrderByIdAsc()) {
                views.add(new TemplateView(entity.getCode(), entity.getName(), entity.getContent(),
                        "CUSTOM", true, Boolean.TRUE.equals(entity.getEnabled())));
            }
        }
        return views;
    }

    /** 兼容旧调用：按风格选内置模板 */
    public Rendered render(String style, Map<String, String> variables) {
        String key = "formal".equalsIgnoreCase(style) ? "formal" : "concise";
        Template template = builtins.getOrDefault(key, new Template(key, DEFAULT_CONCISE));
        return renderTemplate(template, variables);
    }

    /** 按模板 ID 渲染：内置 concise/formal 与自定义 code 均支持 */
    public Rendered renderById(String templateId, Map<String, String> variables) {
        return renderTemplate(resolve(templateId), variables);
    }

    /** 生成时决定实际使用的模板 ID：自定义模板优先于个人资料里的风格 */
    public String effectiveTemplateId(String configured, String style) {
        if (isCustom(configured)) return configured;
        return "formal".equalsIgnoreCase(style) ? "formal" : "concise";
    }

    private Template resolve(String templateId) {
        if (templateId != null && builtins.containsKey(templateId.toLowerCase())) {
            return builtins.get(templateId.toLowerCase());
        }
        if (repository != null && templateId != null) {
            Optional<GreetingTemplate> found = repository.findByCode(templateId);
            if (found.isPresent() && Boolean.TRUE.equals(found.get().getEnabled())) {
                GreetingTemplate t = found.get();
                return new Template(t.getCode(), t.getContent());
            }
        }
        return builtins.getOrDefault("concise", new Template("concise", DEFAULT_CONCISE));
    }

    private Rendered renderTemplate(Template template, Map<String, String> variables) {
        return new Rendered(template.id(), renderText(template.content(), variables));
    }

    /** 渲染任意文本中的事实占位符；未知占位符原样保留，由校验器拦截。 */
    public String renderText(String text, Map<String, String> variables) {
        if (text == null) return "";
        String result = text;
        if (variables != null) {
            for (Map.Entry<String, String> e : variables.entrySet()) {
                String value = e.getValue() == null ? "" : e.getValue();
                result = result.replace("{{" + e.getKey() + "}}", value);
            }
        }
        return result;
    }

    public boolean isValidTemplateId(String templateId) {
        if (templateId == null) return false;
        String id = templateId.trim().toLowerCase();
        if (id.isEmpty()) return false;
        if ("free".equals(id) || builtins.containsKey(id)) return true;
        return repository != null && repository.findByCode(id)
                .filter(t -> Boolean.TRUE.equals(t.getEnabled())).isPresent();
    }

    public boolean isCustom(String templateId) {
        return templateId != null && templateId.startsWith("custom_");
    }

    @Transactional
    public TemplateView create(String name, String content) {
        validate(name, content);
        if (repository == null) throw new IllegalStateException("模板仓库不可用");
        GreetingTemplate entity = new GreetingTemplate();
        entity.setCode(generateCode());
        entity.setName(name.trim());
        entity.setContent(content.trim());
        entity.setSource("CUSTOM");
        entity.setEnabled(true);
        GreetingTemplate saved = repository.save(entity);
        return toView(saved);
    }

    @Transactional
    public TemplateView update(String code, String name, String content) {
        GreetingTemplate entity = requireCustom(code);
        validate(name, content);
        entity.setName(name.trim());
        entity.setContent(content.trim());
        entity.touch();
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String code) {
        repository.delete(requireCustom(code));
    }

    /** 用给定变量试渲染；返回 content 字段即渲染结果 */
    public TemplateView preview(String code, Map<String, String> variables) {
        TemplateView view = list().stream()
                .filter(v -> v.code().equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("模板不存在"));
        String rendered = renderTemplate(new Template(view.code(), view.content()), variables).text();
        return new TemplateView(view.code(), view.name(), rendered, view.source(), view.editable(), view.enabled());
    }

    private TemplateView toView(GreetingTemplate entity) {
        return new TemplateView(entity.getCode(), entity.getName(), entity.getContent(),
                "CUSTOM", true, Boolean.TRUE.equals(entity.getEnabled()));
    }

    private GreetingTemplate requireCustom(String code) {
        if (repository == null || code == null) throw new IllegalArgumentException("模板不存在");
        GreetingTemplate entity = repository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("模板不存在"));
        if (!"CUSTOM".equalsIgnoreCase(entity.getSource())) {
            throw new IllegalArgumentException("内置模板不可修改");
        }
        return entity;
    }

    private void validate(String name, String content) {
        if (name == null || name.isBlank() || name.trim().length() > 64) {
            throw new IllegalArgumentException("模板名称需在 1–64 字符之间");
        }
        if (content == null) {
            throw new IllegalArgumentException("模板正文不能为空");
        }
        String text = content.trim();
        if (text.length() < 20 || text.length() > 1000) {
            throw new IllegalArgumentException("模板正文需在 20–1000 字符之间");
        }
        Matcher matcher = SLOT.matcher(text);
        Set<String> found = new LinkedHashSet<>();
        while (matcher.find()) found.add(matcher.group(1));
        for (String slot : found) {
            if (!ALLOWED_SLOTS.contains(slot)) {
                throw new IllegalArgumentException("未知占位符：" + slot);
            }
        }
        if (found.stream().noneMatch(IDENTITY_SLOTS::contains)) {
            throw new IllegalArgumentException("模板至少需要一个身份占位符：school / schoolFull / schoolShort");
        }
        String withoutSlots = text.replaceAll("\\{\\{\\s*[a-zA-Z][a-zA-Z0-9]*\\s*\\}\\}", "");
        if (LITERAL_SCHEDULE.matcher(withoutSlots).find()) {
            throw new IllegalArgumentException("模板不得写死月数或天数，请使用 {{months}} / {{days}}");
        }
    }

    private String generateCode() {
        for (int i = 0; i < 10; i++) {
            String code = "custom_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            if (repository.findByCode(code).isEmpty()) return code;
        }
        throw new IllegalStateException("无法生成唯一模板编号");
    }

    public Set<String> allowedSlots() {
        return Set.copyOf(ALLOWED_SLOTS);
    }

    /** 供设置页下拉栏展示：变量名、中文名与解释，按定义顺序返回 */
    public List<SlotView> slotViews() {
        List<SlotView> views = new ArrayList<>();
        for (Map.Entry<String, String[]> e : SLOT_META.entrySet()) {
            String[] meta = e.getValue();
            views.add(new SlotView(e.getKey(), meta[0], meta[1]));
        }
        return views;
    }

    public record SlotView(String name, String label, String desc) {}
    public record Template(String id, String content) {}
    public record Rendered(String templateId, String text) {}
    public record TemplateView(String code, String name, String content, String source,
                               boolean editable, boolean enabled) {}
}
