package com.allst.springboot.web;

import com.allst.springboot.common.api.ApiResult;
import com.allst.springboot.common.api.ResultCode;
import com.allst.springboot.common.exception.BizException;
import com.allst.springboot.domain.repo.SecDocumentRepository;
import com.allst.springboot.security.abac.AbacDecision;
import com.allst.springboot.security.abac.AbacDemoService;
import com.allst.springboot.security.abac.AbacService;
import com.allst.springboot.web.dto.DocumentView;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * ABAC 演示入口。链上只要求已登录（WebSecurityConfig apiChain），细粒度全在策略引擎。
 * <pre>
 * GET /api/abac/docs            列出演示文档（属性原样带出，方便对照）
 * GET /api/abac/docs/{id}       注解判定读权限，403 即策略拒绝
 * PUT /api/abac/docs/{id}       注解判定写权限
 * GET /api/abac/decision        返回完整判定轨迹，回答「为什么放行/拒绝」
 * </pre>
 */
@RestController
@RequestMapping("/api/abac")
public class AbacDemoController {

    private final AbacDemoService demo;
    private final AbacService abac;
    private final SecDocumentRepository documents;

    public AbacDemoController(AbacDemoService demo, AbacService abac, SecDocumentRepository documents) {
        this.demo = demo;
        this.abac = abac;
        this.documents = documents;
    }

    @GetMapping("/docs")
    public ApiResult<List<DocumentView>> docs() {
        List<DocumentView> views = new ArrayList<>();
        documents.findAll().forEach(document -> views.add(DocumentView.from(document)));
        return ApiResult.ok(views);
    }

    @GetMapping("/docs/{id}")
    public ApiResult<DocumentView> read(@PathVariable Long id) {
        return ApiResult.ok(demo.read(id));
    }

    @PutMapping("/docs/{id}")
    public ApiResult<DocumentView> write(@PathVariable Long id) {
        return ApiResult.ok(demo.write(id));
    }

    @GetMapping("/decision")
    public ApiResult<AbacDecision> decision(Authentication authentication,
                                            @RequestParam Long id,
                                            @RequestParam(defaultValue = "read") String action) {
        if (!"read".equals(action) && !"write".equals(action)) {
            throw new BizException(ResultCode.VALIDATION, 400, "action 只支持 read / write");
        }
        return ApiResult.ok(abac.decide(authentication, id, action));
    }
}