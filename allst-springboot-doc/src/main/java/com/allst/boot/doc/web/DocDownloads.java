package com.allst.boot.doc.web;

import com.allst.boot.doc.DocPayload;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/**
 * 下载响应统一构造。
 * <p>
 * 把「Content-Type、Content-Disposition、中文文件名编码」这些易错细节收在一处，
 * 控制器只需 {@code return DocDownloads.of(payload);}。
 * <p>
 * 中文文件名必须用 RFC 5987 的 {@code filename*=UTF-8''...} 形式，
 * 直接塞中文进 {@code filename=} 在部分浏览器会乱码——这是下载接口最常见的线上问题。
 * Spring 的 {@link ContentDisposition} 会自动处理编码。
 */
public final class DocDownloads {

    private DocDownloads() {
    }

    public static ResponseEntity<byte[]> of(DocPayload payload) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(payload.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(payload.getType().getContentType()))
                .contentLength(payload.size())
                .body(payload.getContent());
    }
}