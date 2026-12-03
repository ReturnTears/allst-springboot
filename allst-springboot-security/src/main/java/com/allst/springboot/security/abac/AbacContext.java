package com.allst.springboot.security.abac;

import lombok.Getter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ABAC 判定输入：主体、资源、环境三组属性 + 请求的操作。
 * <p>
 * 属性名是策略与上下文之间的契约，集中定义在这里：
 * <pre>
 * subject.username    当前登录名
 * subject.authorities 角色码 + 权限码（登录时已摊平，与 hasRole/hasAuthority 同源）
 * resource.type       资源类型，如 document
 * resource.owner      资源属主用户名
 * resource.status     draft / published / archived
 * resource.sensitivity normal / high
 * environment.hour    请求时刻的小时（0-23，服务器时区）
 * </pre>
 * 上下文是不可变的：策略只读不写，避免前一条策略改掉属性影响后一条。
 */
@Getter
public class AbacContext {

    public static final String SUBJECT_USERNAME = "username";
    public static final String SUBJECT_AUTHORITIES = "authorities";
    public static final String RESOURCE_TYPE = "type";
    public static final String RESOURCE_OWNER = "owner";
    public static final String RESOURCE_STATUS = "status";
    public static final String RESOURCE_SENSITIVITY = "sensitivity";
    public static final String ENVIRONMENT_HOUR = "hour";

    private final String action;
    private final Map<String, Object> subject;
    private final Map<String, Object> resource;
    private final Map<String, Object> environment;

    private AbacContext(String action, Map<String, Object> subject,
                        Map<String, Object> resource, Map<String, Object> environment) {
        this.action = action;
        this.subject = Collections.unmodifiableMap(new LinkedHashMap<>(subject));
        this.resource = Collections.unmodifiableMap(new LinkedHashMap<>(resource));
        this.environment = Collections.unmodifiableMap(new LinkedHashMap<>(environment));
    }

    public static AbacContext of(String action, Map<String, Object> subject,
                                 Map<String, Object> resource, Map<String, Object> environment) {
        return new AbacContext(action, subject, resource, environment);
    }

    public Object subjectAttr(String name) {
        return subject.get(name);
    }

    public Object resourceAttr(String name) {
        return resource.get(name);
    }

    public Object environmentAttr(String name) {
        return environment.get(name);
    }
}