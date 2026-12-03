package com.allst.springboot.domain.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 演示用的文档资源，ABAC 与 ACL 两套授权都拿它当受保护对象，方便对照两种模型的判定差异。
 * <p>
 * ABAC 看它的属性：owner（属主）、status（draft/published/archived）、sensitivity（normal/high）。
 * ACL 看它的对象标识：objectType 固定为 {@code document}，objectId 就是这里的 id。
 * 见 docs/11-abac-integration.md、docs/12-acl-integration.md。
 */
@Getter
@Setter
@Entity
@Table(name = "sec_document")
public class SecDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String title;

    /** 属主用户名。ABAC 的属主策略用它和当前登录名比对；不建外键，种子数据与账号初始化互不依赖。 */
    @Column(nullable = false, length = 64)
    private String owner;

    /** draft / published / archived。未发布资源只有属主和管理员能读。 */
    @Column(nullable = false, length = 16)
    private String status;

    /** normal / high。高敏资源只允许在工作时间访问。 */
    @Column(nullable = false, length = 16)
    private String sensitivity;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}