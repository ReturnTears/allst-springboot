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
import javax.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * ACL 条目：某个主体（用户或角色）对某个对象（objectType + objectId）拥有某项操作权限。
 * 一行就是一条「谁-对什么-能做什么」的授权记录，判定只看这张表，不看角色继承。
 * 见 docs/12-acl-integration.md。
 */
@Getter
@Setter
@Entity
@Table(name = "sec_acl_entry",
        uniqueConstraints = @UniqueConstraint(name = "uk_acl_entry",
                columnNames = {"object_type", "object_id", "principal_type", "principal_id", "permission"}))
public class SecAclEntry {

    /** 主体类型：按用户名授权。 */
    public static final String PRINCIPAL_USER = "user";
    /** 主体类型：按角色授权，principalId 存角色码（如 ROLE_USER）。 */
    public static final String PRINCIPAL_ROLE = "role";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 资源类型，如 document。与 hasPermission(id, 'document', 'read') 里的 targetType 对应。 */
    @Column(name = "object_type", nullable = false, length = 32)
    private String objectType;

    /** 资源标识，字符串存放以兼容 Long 主键与其他形式的业务标识。 */
    @Column(name = "object_id", nullable = false, length = 64)
    private String objectId;

    @Column(name = "principal_type", nullable = false, length = 8)
    private String principalType;

    /** user 时为用户名，role 时为角色码。 */
    @Column(name = "principal_id", nullable = false, length = 64)
    private String principalId;

    /** 操作权限码：read / write / delete / grant。 */
    @Column(nullable = false, length = 32)
    private String permission;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}