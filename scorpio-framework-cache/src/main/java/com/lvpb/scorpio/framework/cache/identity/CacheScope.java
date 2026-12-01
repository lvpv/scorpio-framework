package com.lvpb.scorpio.framework.cache.identity;

/**
 * 缓存身份隔离作用域（24 号 Q4 裁决——三档 + org 档留扩展位）
 *
 * <p><b>档位语义</b>（key 身份段形态见 CacheConstants）：</p>
 * <ul>
 *   <li>{@link #GLOBAL}——全租户共享一份（身份段 "global"，不取身份）</li>
 *   <li>{@link #TENANT}——租户内共享（身份段 t:{tenantId}）</li>
 *   <li>{@link #TENANT_USER}——用户独享（身份段 t:{tenantId}:u:{userId}）</li>
 *   <li>{@link #TENANT_USER_ORG}——用户+激活组织（身份段 t:{t}:u:{u}:o:{o}）</li>
 * </ul>
 *
 * <p><b>身份缺失 fail-safe 穿透</b>：TENANT 缺租户 / TENANT_USER 缺用户 →
 * 不缓存直接执行（宁可不缓存不可串数据——降级共享=泄漏事故，穿透=性能损失）。
 * 穿透永远指安全方向（06 号缓存 fail-open 宪法家族）。</p>
 *
 * <p><b>org 档（Q4-Ext）</b>：多组织工作台场景兑现——core UserInfo 预留的
 * activeOrgId 字段即本档数据源（原 Q4"无激活组织"判断经用户场景修正）。</p>
 *
 * @author lvpb
 */
public enum CacheScope {

    /**
     * 全局共享（不取身份）
     */
    GLOBAL,

    /**
     * 租户内共享
     */
    TENANT,

    /**
     * 用户独享
     */
    TENANT_USER,

    /**
     * 用户+激活组织（多组织工作台场景——Q4-Ext：用户可加入多租户、租户内可属
     * 多组织；本档按 {@code activeOrgId}（当前激活组织单值）隔离——切换组织即
     * 切换缓存视角，不按 orgIds 归属集合拼 key（组合爆炸/归属变更全失效））
     */
    TENANT_USER_ORG,

    /**
     * 未指定（方法注解覆盖位专用哨兵——语义"跟随类声明"；类级声明与注册定义
     * 不允许此值，Registry 校验拒绝）
     */
    UNDEFINED
}
