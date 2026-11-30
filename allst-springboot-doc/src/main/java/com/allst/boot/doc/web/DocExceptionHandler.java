package com.allst.boot.doc.web;

import com.allst.boot.doc.DocException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 集中异常处理。
 * <p>
 * 因为服务层是「先生成完整字节再输出」，失败时还没往响应流写过数据，
 * 所以这里能安全地返回 JSON 错误 + 4xx/5xx 状态码。
 * <p>
 * 若改成边生成边写响应流，一旦中途失败就无法再改状态码（头已发出），
 * 前端会收到一个损坏的文件——这是选择 byte[] 载体的重要原因。
 */
@RestControllerAdvice(basePackages = "com.allst.boot.doc.web")
public class DocExceptionHandler {

    @ExceptionHandler(DocException.class)
    public ResponseEntity<Map<String, Object>> handleDoc(DocException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegal(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception ex) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "文档处理失败: " + ex.getClass().getSimpleName());
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("status", status.value());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}