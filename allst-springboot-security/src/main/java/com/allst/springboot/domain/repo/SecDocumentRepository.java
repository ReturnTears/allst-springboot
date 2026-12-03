package com.allst.springboot.domain.repo;

import com.allst.springboot.domain.entity.SecDocument;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 演示文档资源。ABAC 按属性判定，ACL 按对象标识判定，两边共用这份数据。
 */
public interface SecDocumentRepository extends JpaRepository<SecDocument, Long> {
}