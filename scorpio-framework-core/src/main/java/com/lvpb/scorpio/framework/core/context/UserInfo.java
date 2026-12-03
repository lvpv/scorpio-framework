package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 用户身份快照（不可变数据；不含鉴权判定方法）。
 *
 * <p>是否超管/是否有权由 Sa-Token 或调用方自行依据 {@link #roleKeys}/{@link #permissions} 判断。
 * 角色/权限常量见 {@link CommonConstants}（本类转发以保持既有引用）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
@Builder
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class UserInfo {

    /** 超级管理员角色标识 */
    public static final String ROLE_SUPER_ADMIN = CommonConstants.ROLE_SUPER_ADMIN;

    /** 租户管理员角色标识 */
    public static final String ROLE_TENANT_ADMIN = CommonConstants.ROLE_TENANT_ADMIN;

    /** 全权限通配符 */
    public static final String PERMISSION_ALL = CommonConstants.PERMISSION_ALL;

    /** 用户 ID */
    private final Long userId;

    /** 登录名 */
    private final String username;

    /** 用户编码（工号） */
    private final String userCode;

    /** 姓名 */
    private final String realName;

    /** 邮箱 */
    private final String email;

    /** 头像地址 */
    private final String avatar;

    /** 用户类型 */
    private final Integer userType;

    /** 用户状态 */
    private final Integer userStatus;

    /** 当前租户 ID（单租户部署恒为 1） */
    private final Long tenantId;

    /** 租户名称 */
    private final String tenantName;

    /** 可切换租户 ID 集合 */
    private final Set<Long> tenantIds;

    /** 角色 ID 集合 */
    private final Set<Long> roleIds;

    /** 角色标识集合（展示/透传；鉴权走 Sa-Token） */
    private final Set<String> roleKeys;

    /** 权限标识集合（展示/透传；鉴权走 Sa-Token） */
    private final Set<String> permissions;

    /** 所属组织 ID 集合 */
    private final Set<Long> orgIds;

    /** 主组织 ID */
    private final Long mainOrgId;

    /** 当前生效组织 ID */
    private final Long activeOrgId;

    /** 当前生效组织名称 */
    private final String activeOrgName;

    /** 部门名称 */
    private final String deptName;

    /** 行政区划编码 */
    private final String regionCode;

    /** 行政区划名称 */
    private final String regionName;

    /** 行政区划层级 */
    private final Integer regionLevel;

    /** 行政区划全称（含上级路径） */
    private final String regionFullName;

    /** 登录时间 */
    private final LocalDateTime loginTime;

    /** 登录 IP */
    private final String loginIp;

    /** 登录客户端标识 */
    private final String userClient;
}
