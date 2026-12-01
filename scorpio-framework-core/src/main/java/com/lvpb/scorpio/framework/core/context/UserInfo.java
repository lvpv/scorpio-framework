package com.lvpb.scorpio.framework.core.context;

import cn.hutool.core.collection.CollUtil;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 用户身份快照（不可变，26 字段结构统一、值分场景）
 *
 * <p>TODO(规格对齐)：11 号规格 Q-F1-06 记"23 字段"但未给出字段清单，任务书枚举
 * 为 26 项，本类按枚举清单全量实现（26 项），以枚举清单为准。</p>
 *
 * <p>"结构统一值分场景"：本类不做 null 保护逻辑，字段直接可空——由写入方
 * （auth LoginInterceptor 每请求从 Redis 会话还原）按场景保证取值：</p>
 * <ul>
 *   <li>恒有值：userId / username / userStatus / tenantId / tenantIds
 *       （单租户部署 tenantIds=常量 1，永不 null）</li>
 *   <li>可空：orgIds(空集合兜底语义) / mainOrgId / activeOrgId / regionCode /
 *       regionName / email / avatar 等</li>
 * </ul>
 *
 * <p>不可变：全字段 private final + builder 构建 + 私有全参构造，
 * 一经写入 {@link UserContext} 在本次请求内不再变化。</p>
 *
 * <p>管理员判定契约（core 层约定，auth 模块写会话时须对齐）：</p>
 * <ul>
 *   <li>超管：roleKeys 含 {@link #ROLE_SUPER_ADMIN} 或 permissions 含 {@link #PERMISSION_ALL}</li>
 *   <li>租户管理员：roleKeys 含 {@link #ROLE_TENANT_ADMIN}</li>
 * </ul>
 *
 * @author lvpb
 */
@Getter
@Builder
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class UserInfo {

    /**
     * 超级管理员角色标识（通用常量已上收 CommonConstants，此处引用转发保持公共 API 零破坏）
     */
    public static final String ROLE_SUPER_ADMIN = CommonConstants.ROLE_SUPER_ADMIN;

    /**
     * 租户管理员角色标识（通用常量已上收 CommonConstants，此处引用转发保持公共 API 零破坏）
     */
    public static final String ROLE_TENANT_ADMIN = CommonConstants.ROLE_TENANT_ADMIN;

    /**
     * 全权限通配符（通用常量已上收 CommonConstants，此处引用转发保持公共 API 零破坏）
     */
    public static final String PERMISSION_ALL = CommonConstants.PERMISSION_ALL;

    // ==================== 身份主键 ====================

    /**
     * 用户 ID
     */
    private final Long userId;

    /**
     * 登录名
     */
    private final String username;

    /**
     * 用户编码（工号）
     */
    private final String userCode;

    /**
     * 姓名
     */
    private final String realName;

    /**
     * 邮箱
     */
    private final String email;

    /**
     * 头像地址
     */
    private final String avatar;

    /**
     * 用户类型
     */
    private final Integer userType;

    /**
     * 用户状态
     */
    private final Integer userStatus;

    // ==================== 租户 ====================

    /**
     * 当前租户 ID（单租户部署恒为 1）
     */
    private final Long tenantId;

    /**
     * 租户名称
     */
    private final String tenantName;

    /**
     * 可切换租户 ID 集合
     */
    private final Set<Long> tenantIds;

    // ==================== 角色/权限 ====================

    /**
     * 角色 ID 集合
     */
    private final Set<Long> roleIds;

    /**
     * 角色标识集合（管理员判定依据）
     */
    private final Set<String> roleKeys;

    /**
     * 权限标识集合
     */
    private final Set<String> permissions;

    // ==================== 组织 ====================

    /**
     * 所属组织 ID 集合（可空/空集合）
     */
    private final Set<Long> orgIds;

    /**
     * 主组织 ID（可空）
     */
    private final Long mainOrgId;

    /**
     * 当前生效组织 ID（可空）
     */
    private final Long activeOrgId;

    /**
     * 当前生效组织名称（可空）
     */
    private final String activeOrgName;

    /**
     * 部门名称
     */
    private final String deptName;

    // ==================== 行政区划 ====================

    /**
     * 行政区划编码
     */
    private final String regionCode;

    /**
     * 行政区划名称
     */
    private final String regionName;

    /**
     * 行政区划层级
     */
    private final Integer regionLevel;

    /**
     * 行政区划全称（含上级路径）
     */
    private final String regionFullName;

    // ==================== 会话元数据 ====================

    /**
     * 登录时间
     */
    private final LocalDateTime loginTime;

    /**
     * 登录 IP
     */
    private final String loginIp;

    /**
     * 登录客户端标识
     */
    private final String userClient;

    /**
     * 是否超级管理员：roleKeys 含超管标识 或 permissions 含全权限通配符。
     *
     * @return 超管返回 true
     */
    public boolean isAdmin() {
        return CollUtil.contains(roleKeys, ROLE_SUPER_ADMIN)
                || CollUtil.contains(permissions, PERMISSION_ALL);
    }

    /**
     * 是否租户管理员：roleKeys 含租户管理员标识（超管天然为租户管理员）。
     *
     * @return 租户管理员返回 true
     */
    public boolean isTenantAdmin() {
        return isAdmin() || CollUtil.contains(roleKeys, ROLE_TENANT_ADMIN);
    }

    /**
     * 断言超管身份，非超管抛 ACCESS_DENIED。
     */
    public void assertAdmin() {
        if (!isAdmin()) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
    }

    /**
     * 是否持有指定权限（超管直通）。
     *
     * @param permission 权限标识
     * @return 持有返回 true
     */
    public boolean hasPermission(String permission) {
        return isAdmin() || CollUtil.contains(permissions, permission);
    }

    /**
     * 是否持有任一权限（超管直通）。
     *
     * @param permissions 权限标识集合
     * @return 持有任一返回 true
     */
    public boolean hasAnyPermission(String... permissions) {
        if (isAdmin()) {
            return true;
        }
        for (String permission : permissions) {
            if (CollUtil.contains(this.permissions, permission)) {
                return true;
            }
        }
        return false;
    }
}
