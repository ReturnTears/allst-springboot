package com.allst.springboot.web.dto;

import com.allst.springboot.domain.entity.SecDocument;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 文档视图。ABAC 与 ACL 演示接口共用，属性原样带出，方便对照判定依据。
 */
@Getter
public class DocumentView {

    private final Long id;
    private final String title;
    private final String owner;
    private final String status;
    private final String sensitivity;
    private final LocalDateTime createdAt;

    private DocumentView(Long id, String title, String owner, String status, String sensitivity, LocalDateTime createdAt) {
        this.id = id;
        this.title = title;
        this.owner = owner;
        this.status = status;
        this.sensitivity = sensitivity;
        this.createdAt = createdAt;
    }

    public static DocumentView from(SecDocument document) {
        return new DocumentView(document.getId(), document.getTitle(), document.getOwner(),
                document.getStatus(), document.getSensitivity(), document.getCreatedAt());
    }
}