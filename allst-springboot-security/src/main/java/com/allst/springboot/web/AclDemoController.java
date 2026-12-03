package com.allst.springboot.web;

import com.allst.springboot.common.api.ApiResult;
import com.allst.springboot.domain.entity.SecAclEntry;
import com.allst.springboot.security.acl.AclDemoService;
import com.allst.springboot.security.acl.AclService;
import com.allst.springboot.web.dto.AclGrantRequest;
import com.allst.springboot.web.dto.DocumentView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * ACL 演示入口。读/写走对象条目判定；条目的查询、授予、撤销在 AclService 上要求 ROLE_ADMIN。
 * <pre>
 * GET    /api/acl/docs/{id}                有 read 条目才放行
 * PUT    /api/acl/docs/{id}                有 write 条目才放行
 * GET    /api/acl/entries                  列出某对象的授权条目（管理员）
 * POST   /api/acl/grant                    授予条目（管理员，幂等）
 * DELETE /api/acl/revoke                   撤销条目（管理员）
 * </pre>
 */
@RestController
@RequestMapping("/api/acl")
public class AclDemoController {

    private final AclDemoService demo;
    private final AclService acl;

    public AclDemoController(AclDemoService demo, AclService acl) {
        this.demo = demo;
        this.acl = acl;
    }

    @GetMapping("/docs/{id}")
    public ApiResult<DocumentView> read(@PathVariable Long id) {
        return ApiResult.ok(demo.read(id));
    }

    @PutMapping("/docs/{id}")
    public ApiResult<DocumentView> write(@PathVariable Long id) {
        return ApiResult.ok(demo.write(id));
    }

    @GetMapping("/entries")
    public ApiResult<List<SecAclEntry>> entries(@RequestParam(defaultValue = "document") String objectType,
                                                @RequestParam String objectId) {
        return ApiResult.ok(acl.listEntries(objectType, objectId));
    }

    @PostMapping("/grant")
    public ApiResult<SecAclEntry> grant(@Valid @RequestBody AclGrantRequest request) {
        return ApiResult.ok(acl.grant(request.getObjectType(), request.getObjectId(),
                request.getPrincipalType(), request.getPrincipalId(), request.getPermission()));
    }

    @DeleteMapping("/revoke")
    public ApiResult<Void> revoke(@Valid @RequestBody AclGrantRequest request) {
        acl.revoke(request.getObjectType(), request.getObjectId(),
                request.getPrincipalType(), request.getPrincipalId(), request.getPermission());
        return ApiResult.ok(null);
    }
}