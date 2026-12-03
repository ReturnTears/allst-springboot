package com.allst.springboot.security.acl;

import com.allst.springboot.common.api.ResultCode;
import com.allst.springboot.common.exception.BizException;
import com.allst.springboot.domain.repo.SecDocumentRepository;
import com.allst.springboot.web.dto.DocumentView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ACL 方法注解示例。与 {@code MethodDemoService.readUser} 的 hasPermission 写法完全一致，
 * 只是资源类型换成 document：表达式进入 {@code DomainPermissionEvaluator}，
 * user 以外的类型委托 {@link AclService} 查 sec_acl_entry 条目。
 * <p>
 * {@code GET /api/acl/docs/{id}} → {@link #read(Long)}，没有 read 条目就 403，角色再大也不放行。
 * {@code PUT /api/acl/docs/{id}} → {@link #write(Long)}，同理看 write 条目。
 */
@Service
public class AclDemoService {

    private final SecDocumentRepository documents;

    public AclDemoService(SecDocumentRepository documents) {
        this.documents = documents;
    }

    @PreAuthorize("hasPermission(#id, 'document', 'read')")
    @Transactional(readOnly = true)
    public DocumentView read(Long id) {
        return DocumentView.from(documents.findById(id)
                .orElseThrow(() -> new BizException(ResultCode.VALIDATION, 400, "文档不存在")));
    }

    @PreAuthorize("hasPermission(#id, 'document', 'write')")
    @Transactional(readOnly = true)
    public DocumentView write(Long id) {
        // 演示只验证条目判定，不落库改内容。
        return DocumentView.from(documents.findById(id)
                .orElseThrow(() -> new BizException(ResultCode.VALIDATION, 400, "文档不存在")));
    }
}