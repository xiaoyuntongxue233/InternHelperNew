package com.zhou.internhelper.web;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P2-1：所有错误响应必须同时具备 success=false / code / message。
 * 用 ControllerAdvice slice（直接调用各异常处理器）锁定契约，避免只测到某一条路径。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private void assertError(ResponseEntity<Map<String, Object>> response, HttpStatus status) {
        assertEquals(status, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertTrue(body != null, "错误响应不能为空");
        assertEquals(Boolean.FALSE, body.get("success"), "错误响应必须带 success=false");
        assertTrue(body.get("code") instanceof Integer, "错误响应必须带数字 code");
        assertEquals(status.value(), body.get("code"), "code 必须与 HTTP 状态码一致");
        assertTrue(body.get("message") instanceof String && !((String) body.get("message")).isBlank(),
                "错误响应必须带可读 message");
        assertFalse(body.containsKey("data"), "不引入 {code,data} 包裹");
    }

    @Test
    void 参数错误响应含三字段() {
        assertError(handler.handleBadRequest(new IllegalArgumentException("参数错误")), HttpStatus.BAD_REQUEST);
    }

    @Test
    void 绑定校验错误响应含三字段() {
        assertError(handler.handleBadBinding(
                new MissingServletRequestParameterException("ids", "List")), HttpStatus.BAD_REQUEST);
    }

    @Test
    void 资源不存在响应含三字段() {
        assertError(handler.handleNotFound(new NoResourceFoundException(HttpMethod.GET, "/missing")), HttpStatus.NOT_FOUND);
    }

    @Test
    void 方法不支持响应含三字段() {
        assertError(handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("PATCH")), HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void 约束冲突响应含三字段() {
        assertError(handler.handleConflict(new DataIntegrityViolationException("dup")), HttpStatus.CONFLICT);
    }

    @Test
    void 未知异常响应含三字段且不泄露细节() {
        ResponseEntity<Map<String, Object>> response = handler.handleOther(new RuntimeException("secret-detail"));
        assertError(response, HttpStatus.INTERNAL_SERVER_ERROR);
        assertTrue(!response.getBody().containsValue("secret-detail"), "不得透传内部异常细节");
    }
}
