package com.allst.springboot.web.dto;

import lombok.Getter;
import lombok.Setter;

import javax.validation.constraints.NotBlank;

/**
 * ACL 授予/撤销请求。撤销复用同一结构，多出的字段忽略即可。
 */
@Getter
@Setter
public class AclGrantRequest {

    @NotBlank
    private String objectType;

    @NotBlank
    private String objectId;

    /** user 或 role。 */
    @NotBlank
    private String principalType;

    /** user 时为用户名，role 时为角色码。 */
    @NotBlank
    private String principalId;

    /** read / write / delete / grant。 */
    @NotBlank
    private String permission;
}