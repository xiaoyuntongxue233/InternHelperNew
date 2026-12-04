package com.zhou.internhelper.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhou.internhelper.controller.JobController;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P2-2：DTO 只做边界格式校验；逐条锁定关键规则，防止注解被误删。 */
class DtoValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    @Test
    void 设置项枚举与清空开关被校验() {
        SettingsPatchRequest req = new SettingsPatchRequest();
        req.setEngine("BAD");
        req.setClearApiKey("yes");
        Set<?> violations = validator.validate(req);
        assertEquals(2, violations.size());
    }

    @Test
    void 设置项允许的字段全部通过且未提交字段不进patch() {
        SettingsPatchRequest req = new SettingsPatchRequest();
        req.setEngine("RULE");
        req.setApiKey("");
        req.setClearApiKey("true");
        assertTrue(validator.validate(req).isEmpty());
        assertEquals(Set.of("engine", "apiKey", "clearApiKey"), req.toPatch().keySet());
    }

    @Test
    void 空Key视为不修改的语义由DTO保留() {
        SettingsPatchRequest req = new SettingsPatchRequest();
        req.setApiKey("");
        assertTrue(validator.validate(req).isEmpty(), "空串不得被 DTO 拒绝，清空由 clearApiKey 决定");
    }

    @Test
    void 测试连接请求体长度与URL形态被校验() {
        TestConnectionRequest bad = new TestConnectionRequest("k", "file:///etc/passwd", "m", "8000");
        assertFalse(validator.validate(bad).isEmpty());
        assertTrue(validator.validate(new TestConnectionRequest("k", "https://1.1.1.1/v1", "m", "8000")).isEmpty());
    }

    @Test
    void 个人资料超长文本被校验而越界数值留给收敛逻辑() {
        ProfilePatchRequest req = new ProfilePatchRequest();
        req.setEvidence("x".repeat(2001));
        req.setMinLen(1);
        assertFalse(validator.validate(req).isEmpty(), "evidence 超长应被拦截");
        ProfilePatchRequest ok = new ProfilePatchRequest();
        ok.setMinLen(1);
        ok.setMaxLen(9999);
        assertTrue(validator.validate(ok).isEmpty(), "数值越界仍交给既有 clamp 逻辑");
    }

    @Test
    void 批量ID与状态被校验() {
        assertFalse(validator.validate(new IdsRequest(List.of())).isEmpty());
        assertFalse(validator.validate(new JobController.BatchStatusRequest(List.of(1L), "BAD")).isEmpty());
        assertTrue(validator.validate(new JobController.BatchStatusRequest(List.of(1L), "NEW")).isEmpty());
    }

    @Test
    void 话术与模板长度被校验() {
        assertFalse(validator.validate(new GreetingSaveRequest("x".repeat(2001))).isEmpty());
        assertFalse(validator.validate(new TemplateWriteRequest("n", "x".repeat(1001))).isEmpty());
        assertTrue(validator.validate(new TemplateWriteRequest("n", "x".repeat(1000))).isEmpty());
    }

    @Test
    void 导入JSON顶层结构被校验() throws Exception {
        ObjectMapper om = new ObjectMapper();
        assertFalse(validator.validate(new ImportRequest(om.readTree("{\"other\":[]}"))).isEmpty());
        assertTrue(validator.validate(new ImportRequest(om.readTree("[{\"company\":\"a\"}]"))).isEmpty());
        assertTrue(validator.validate(new ImportRequest(om.readTree("{\"jobs\":[]}"))).isEmpty());
    }

    @Test
    void 备份恢复必备字段被校验() {
        assertFalse(validator.validate(new BackupRestoreRequest("", java.util.Map.of())).isEmpty());
        assertTrue(validator.validate(new BackupRestoreRequest("intern-helper-backup", java.util.Map.of())).isEmpty());
    }
}
