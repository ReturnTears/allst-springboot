package com.allst.springboot.bootstrap;

import com.allst.springboot.domain.entity.SecAclEntry;
import com.allst.springboot.domain.entity.SecDocument;
import com.allst.springboot.domain.repo.SecAclEntryRepository;
import com.allst.springboot.domain.repo.SecDocumentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * ABAC / ACL 演示数据。与 {@link SecurityDataInitializer} 分开：账号初始化保持原样，
 * 这里只在演示资源表为空时写入，已有数据的库不会被重复灌入。
 * <p>
 * 文档按 owner 引用种子账号（admin / alice / auditor），不建外键，两个初始化器互不依赖执行顺序。
 * ACL 条目刻意只给 alice 授了「周报」的 read：auditor 虽是 ROLE_AUDITOR，没有条目照样 403，
 * 用来对照「ACL 只认条目、不认角色」与 RBAC 的差异。
 */
@Slf4j
@Component
public class AuthorizationDemoDataInitializer implements ApplicationRunner {

    private final SecDocumentRepository documents;
    private final SecAclEntryRepository entries;

    public AuthorizationDemoDataInitializer(SecDocumentRepository documents, SecAclEntryRepository entries) {
        this.documents = documents;
        this.entries = entries;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (documents.count() == 0) {
            document("alice 的草稿", "alice", "draft", "normal");
            document("已发布公告", "admin", "published", "normal");
            document("高敏财务报告", "admin", "published", "high");
            document("alice 的周报", "alice", "published", "normal");
            log.info("ABAC/ACL 演示文档已就绪：4 篇，属主与敏感度见 sec_document");
        }
        if (entries.count() == 0) {
            // alice 对「alice 的周报」(id=4) 有 read 条目；对「已发布公告」(id=2) 有 write 条目。
            entry("document", "4", SecAclEntry.PRINCIPAL_USER, "alice", "read");
            entry("document", "2", SecAclEntry.PRINCIPAL_USER, "alice", "write");
            // 按角色授权示例：ROLE_ADMIN 对全部演示文档有 read 条目。ACL 只认条目，这些条目就是管理员放行的依据。
            entry("document", "1", SecAclEntry.PRINCIPAL_ROLE, "ROLE_ADMIN", "read");
            entry("document", "2", SecAclEntry.PRINCIPAL_ROLE, "ROLE_ADMIN", "read");
            entry("document", "3", SecAclEntry.PRINCIPAL_ROLE, "ROLE_ADMIN", "read");
            entry("document", "4", SecAclEntry.PRINCIPAL_ROLE, "ROLE_ADMIN", "read");
            log.info("ACL 演示条目已就绪：6 条，见 sec_acl_entry");
        }
    }

    private void document(String title, String owner, String status, String sensitivity) {
        SecDocument document = new SecDocument();
        document.setTitle(title);
        document.setOwner(owner);
        document.setStatus(status);
        document.setSensitivity(sensitivity);
        documents.save(document);
    }

    private void entry(String objectType, String objectId, String principalType, String principalId, String permission) {
        SecAclEntry entry = new SecAclEntry();
        entry.setObjectType(objectType);
        entry.setObjectId(objectId);
        entry.setPrincipalType(principalType);
        entry.setPrincipalId(principalId);
        entry.setPermission(permission);
        entries.save(entry);
    }
}