package com.allst.springboot.security.abac;

import com.allst.springboot.common.api.ResultCode;
import com.allst.springboot.common.exception.BizException;
import com.allst.springboot.domain.repo.SecDocumentRepository;
import com.allst.springboot.web.dto.DocumentView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ABAC 方法注解示例，写法对齐既有的 {@code MethodDemoService}：控制器只转发，判断发生在方法进入之前。
 * <p>
 * {@code GET /api/abac/docs/{id}} → {@link #read(Long)}，表达式 {@code @abac.canRead(authentication, #id)}
 * {@code PUT /api/abac/docs/{id}} → {@link #write(Long)}，表达式 {@code @abac.canWrite(authentication, #id)}
 * <p>
 * 与 RBAC 注解的区别：hasAuthority 只看「权限码在不在列表里」，这里把当前认证、资源属性、环境属性
 * 一起交给策略引擎，同一个人在不同资源、不同时刻会得到不同结果。
 */
@Service
public class AbacDemoService {

    private final SecDocumentRepository documents;

    public AbacDemoService(SecDocumentRepository documents) {
        this.documents = documents;
    }

    @PreAuthorize("@abac.canRead(authentication, #id)")
    @Transactional(readOnly = true)
    public DocumentView read(Long id) {
        return DocumentView.from(documents.findById(id)
                .orElseThrow(() -> new BizException(ResultCode.VALIDATION, 400, "文档不存在")));
    }

    @PreAuthorize("@abac.canWrite(authentication, #id)")
    @Transactional(readOnly = true)
    public DocumentView write(Long id) {
        // 演示只验证写权限判定，不落库改内容；真正的修改逻辑不属于本次集成范围。
        return DocumentView.from(documents.findById(id)
                .orElseThrow(() -> new BizException(ResultCode.VALIDATION, 400, "文档不存在")));
    }
}