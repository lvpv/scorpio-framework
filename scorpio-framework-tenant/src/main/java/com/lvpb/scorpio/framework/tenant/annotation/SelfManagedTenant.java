package com.lvpb.scorpio.framework.tenant.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自管租户标记——显式声明"tenantId 由本实体自行管理，不参与租户行级改写"
 *
 * <p><b>用途</b>：TenantEntityTableScanner 启动扫描时，对"含 tenantId 字段但未继承
 * 租户基类"的实体默认 WARN（防"建了列忘继承"的静默 fail-open）。若该实体是
 * <b>有意</b>自管租户（写入侧经 {@code @TableField(fill = INSERT)} 或 Store 显式
 * 赋值，读取侧经外层路径/方法签名契约保证租户正确），加本注解即声明设计形态，
 * 扫描器对其静音。</p>
 *
 * <p><b>适用形态</b>（三类）：</p>
 * <ul>
 *   <li>关系表（sys_user_role 等）——tenant_id 是归属标记，读取从已隔离父实体出发；</li>
 *   <li>Store 实现表（file_ 与 msg_ 前缀等）——Store SPI 方法签名显式传租户；</li>
 *   <li>联合主键表（file_usage 等）——无单列主键，主键即含 tenant_id。</li>
 * </ul>
 *
 * <p><b>注意</b>：本注解仅影响启动 WARN，<b>不改变行级改写行为</b>——被标注实体
 * 依然不在改写集合内（未继承基类），租户正确性责任在实体 owner。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface SelfManagedTenant {

    /**
     * 自管原因说明（写入启动期 debug 日志，便于巡检）。
     *
     * @return 原因描述
     */
    String value() default "";
}
