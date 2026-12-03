package com.allst.springboot.security.acl;

import com.allst.springboot.common.api.ResultCode;
import com.allst.springboot.common.exception.BizException;
import com.allst.springboot.domain.entity.SecAclEntry;
import com.allst.springboot.domain.repo.SecAclEntryRepository;
import com.allst.springboot.domain.repo.SecRoleRepository;
import com.allst.springboot.domain.repo.SecUserRepository;
import com.allst.springboot.security.user.SecurityUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * ACL 判定与管理。判定规则只有一条：表里存在匹配当前主体与操作的条目就放行，否则拒绝。
 * <p>
 * 主体匹配两种：
 * <ul>
 *   <li>user 条目：principalId 等于当前用户名；</li>
 *   <li>role 条目：principalId（角色码）出现在当前权限列表里。列表是登录时摊平的，
 *       管理员天然带 ROLE_ADMIN，所以 role=ROLE_ADMIN 的条目对管理员生效。</li>
 * </ul>
 * 没有条目 = 拒绝，不做属主推断、不看角色继承——那些是 ABAC 与 RBAC 的职责，三种模型各管各的。
 * 判定入口被 {@code DomainPermissionEvaluator} 对未知资源类型委托调用，
 * 因此 {@code hasPermission(#id, 'document', 'read')} 的 URL/方法表达式都会走到这里。
 */
@Service
public class AclService {

    /** 允许授予的操作码。grant 表示「管理该对象授权」的权限。 */
    private static final Set<String> PERMISSIONS = Set.of("read", "write", "delete", "grant");

    private final SecAclEntryRepository entries;
    private final SecUserRepository users;
    private final SecRoleRepository roles;

    public AclService(SecAclEntryRepository entries, SecUserRepository users, SecRoleRepository roles) {
        this.entries = entries;
        this.users = users;
        this.roles = roles;
    }

    /**
     * 判定入口。DomainPermissionEvaluator 传来的 targetId 可能是 Long/String，统一转字符串比对。
     * 未认证、参数缺失一律拒绝。
     */
    @Transactional(readOnly = true)
    public boolean hasPermission(Authentication authentication, String objectType, Object objectId, String permission) {
        if (authentication == null || !authentication.isAuthenticated()
                || objectType == null || objectId == null || permission == null) {
            return false;
        }
        String username = usernameOf(authentication);
        if (username == null) {
            return false;
        }
        String id = String.valueOf(objectId);
        for (SecAclEntry entry : entries.findByObjectTypeAndObjectId(objectType, id)) {
            if (!entry.getPermission().equals(permission)) {
                continue;
            }
            if (SecAclEntry.PRINCIPAL_USER.equals(entry.getPrincipalType())
                    && entry.getPrincipalId().equals(username)) {
                return true;
            }
            if (SecAclEntry.PRINCIPAL_ROLE.equals(entry.getPrincipalType())
                    && hasAuthority(authentication, entry.getPrincipalId())) {
                return true;
            }
        }
        return false;
    }

    /** 列出某个对象的全部授权条目，管理演示用。 */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<SecAclEntry> listEntries(String objectType, String objectId) {
        return entries.findByObjectTypeAndObjectId(objectType, objectId);
    }

    /**
     * 授予条目。管理通道要求 ROLE_ADMIN；业务通道也可以走
     * {@code @PreAuthorize("hasPermission(#objectId, #objectType, 'grant')")} 让对象授权人自行分发。
     * 重复授予幂等：同一条目已存在时直接返回，不报错。
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public SecAclEntry grant(String objectType, String objectId, String principalType, String principalId, String permission) {
        validate(objectType, objectId, principalType, principalId, permission);
        if (entries.existsByObjectTypeAndObjectIdAndPrincipalTypeAndPrincipalIdAndPermission(
                objectType, objectId, principalType, principalId, permission)) {
            return entries.findByObjectTypeAndObjectId(objectType, objectId).stream()
                    .filter(e -> e.getPrincipalType().equals(principalType)
                            && e.getPrincipalId().equals(principalId)
                            && e.getPermission().equals(permission))
                    .findFirst().orElseThrow();
        }
        SecAclEntry entry = new SecAclEntry();
        entry.setObjectType(objectType);
        entry.setObjectId(objectId);
        entry.setPrincipalType(principalType);
        entry.setPrincipalId(principalId);
        entry.setPermission(permission);
        return entries.save(entry);
    }

    /** 撤销条目。不存在时按业务错误返回，避免调用方误以为撤销成功。 */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void revoke(String objectType, String objectId, String principalType, String principalId, String permission) {
        validate(objectType, objectId, principalType, principalId, permission);
        long removed = entries.deleteByObjectTypeAndObjectIdAndPrincipalTypeAndPrincipalIdAndPermission(
                objectType, objectId, principalType, principalId, permission);
        if (removed == 0) {
            throw new BizException(ResultCode.VALIDATION, 400, "授权条目不存在");
        }
    }

    private void validate(String objectType, String objectId, String principalType, String principalId, String permission) {
        if (objectType == null || objectType.isBlank() || objectId == null || objectId.isBlank()) {
            throw new BizException(ResultCode.VALIDATION, 400, "对象类型与标识不能为空");
        }
        if (!PERMISSIONS.contains(permission)) {
            throw new BizException(ResultCode.VALIDATION, 400, "permission 只支持 read / write / delete / grant");
        }
        if (SecAclEntry.PRINCIPAL_USER.equals(principalType)) {
            if (!users.existsByUsername(principalId)) {
                throw new BizException(ResultCode.VALIDATION, 400, "用户不存在: " + principalId);
            }
        } else if (SecAclEntry.PRINCIPAL_ROLE.equals(principalType)) {
            if (roles.findByCode(principalId).isEmpty()) {
                throw new BizException(ResultCode.VALIDATION, 400, "角色不存在: " + principalId);
            }
        } else {
            throw new BizException(ResultCode.VALIDATION, 400, "principalType 只支持 user / role");
        }
    }

    private String usernameOf(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof SecurityUser) {
            return ((SecurityUser) principal).getUsername();
        }
        return authentication.getName();
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            if (granted.getAuthority().equals(authority)) {
                return true;
            }
        }
        return false;
    }
}