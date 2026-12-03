package com.allst.springboot.security.abac;

import com.allst.springboot.common.api.ResultCode;
import com.allst.springboot.common.exception.BizException;
import com.allst.springboot.domain.entity.SecDocument;
import com.allst.springboot.domain.repo.SecDocumentRepository;
import com.allst.springboot.security.user.SecurityUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ABAC 判定门面（PEP 侧）。负责把「当前认证 + 资源 + 环境」组装成 {@link AbacContext} 再交给引擎。
 * <p>
 * 方法注解这样接：{@code @PreAuthorize("@abac.canRead(authentication, #id)")}，
 * SpEL 里的 {@code @abac} 就是这个 bean，authentication 是表达式根对象自带的当前认证。
 * 属性缺失、资源不存在都按拒绝处理，不向调用方泄露「资源存在但你没权限」之外的信息。
 */
@Service("abac")
public class AbacService {

    private final SecDocumentRepository documents;
    private final AbacPolicyEngine engine;

    public AbacService(SecDocumentRepository documents, AbacPolicyEngine engine) {
        this.documents = documents;
        this.engine = engine;
    }

    /** 布尔入口，给 @PreAuthorize 用。拒绝时由方法安全拦截器抛 AccessDeniedException → 403。 */
    public boolean canRead(Authentication authentication, Long documentId) {
        return decide(authentication, documentId, "read").isAllowed();
    }

    public boolean canWrite(Authentication authentication, Long documentId) {
        return decide(authentication, documentId, "write").isAllowed();
    }

    /** 带轨迹的判定入口，给演示接口用。资源不存在按业务错误返回，不进入策略评估。 */
    @Transactional(readOnly = true)
    public AbacDecision decide(Authentication authentication, Long documentId, String action) {
        SecDocument document = documents.findById(documentId)
                .orElseThrow(() -> new BizException(ResultCode.VALIDATION, 400, "文档不存在"));
        return decide(authentication, document, action, LocalTime.now(ZoneId.of("Asia/Shanghai")).getHour());
    }

    /**
     * 纯属性判定，不查库、不读时钟。环境属性由调用方给定，单元测试直接构造，保证用例与运行时刻无关。
     */
    public AbacDecision decide(Authentication authentication, SecDocument document, String action, int hour) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return AbacDecision.defaultDeny(List.of());
        }
        return engine.decide(context(authentication, document, action, hour));
    }

    private AbacContext context(Authentication authentication, SecDocument document, String action, int hour) {
        Map<String, Object> subject = new HashMap<>();
        List<String> authorities = new ArrayList<>();
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            authorities.add(granted.getAuthority());
        }
        subject.put(AbacContext.SUBJECT_AUTHORITIES, authorities);
        Object principal = authentication.getPrincipal();
        subject.put(AbacContext.SUBJECT_USERNAME, principal instanceof SecurityUser
                ? ((SecurityUser) principal).getUsername() : authentication.getName());

        Map<String, Object> resource = new HashMap<>();
        resource.put(AbacContext.RESOURCE_TYPE, "document");
        resource.put(AbacContext.RESOURCE_OWNER, document.getOwner());
        resource.put(AbacContext.RESOURCE_STATUS, document.getStatus());
        resource.put(AbacContext.RESOURCE_SENSITIVITY, document.getSensitivity());

        Map<String, Object> environment = new HashMap<>();
        environment.put(AbacContext.ENVIRONMENT_HOUR, hour);

        return AbacContext.of(action, subject, resource, environment);
    }
}