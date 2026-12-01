package com.lvpb.scorpio.framework.mybatis.handler;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mybatis.constant.AuditFields;
import com.lvpb.scorpio.framework.mybatis.exception.MybatisReason;
import java.time.LocalDateTime;
import org.apache.ibatis.reflection.MetaObject;
import org.jspecify.annotations.NonNull;

/**
 * 审计字段自动填充器（14 号规格 Q-M05）
 *
 * <p><b>strict 单通道</b>：全部走 strictFill 系——仅当字段当前为 null 时填充，
 * 业务显式设置的值永远优先（比如手工归档数据指定 createBy），框架只兜底不覆盖。
 * 弃 Forge 双通道（instanceof BaseEntity + 手动 setter——绕过注解语义、双逻辑维护）。</p>
 *
 * <p><b>单一权威源</b>（Q-M05 裁决）：操作人只读
 * {@link ExecutionIdentityContext#getIdentity()}，取值链
 * {@code actorUserId → serviceUserId → null}；<b>不 fallback UserContext</b>——
 * auth(F3) 的双写契约由其模块测试防，不由读侧兜底遮丑。无身份填 null——
 * 不编造"0 号系统用户"。</p>
 *
 * <p><b>tenantId 前置填充</b>（14 号规格 Q-M04）：F2 阶段即按字段名约定填充
 * （读 {@link TenantContext}，strict 对无该字段的实体天然 no-op）——F3 的
 * TenantBaseEntity 子类引入后自动获得填充，mybatis 侧零改动；无租户上下文时
 * 跳过（不硬编码平台租户 ID，"单租户默认 1"由 tenant 模块写入上下文）。</p>
 *
 * <p><b>F2 中间态</b>：auth 未落地前 createBy/updateBy 恒 null 属设计内行为
 * （14 号规格"分阶段接通"）；接通后新数据自动带操作人，历史 null 不回填——
 * 它真实记录着"当时无身份链"。</p>
 *
 * <p><b>异常 fail-fast</b>（Forge 采纳）：填充异常包装
 * {@link MybatisReason#AUDIT_FILL_FAILED} 中断业务——审计静默断链比启动失败更危险。</p>
 *
 * @author lvpb
 */
public class AuditMetaObjectHandler implements MetaObjectHandler {

    /**
     * 插入填充：审计四件套 + tenantId + delFlag 兜底。
     *
     * <p>delFlag 兜底填 0：防"手建表忘配 default 0"时插入行被 @TableLogic 查询过滤
     * （查询自动加 del_flag=0 条件，null 行被过滤——数据插进去就查不到的隐蔽雷）。</p>
     *
     * @param metaObject 元对象（非 null）
     */
    @Override
    public void insertFill(@NonNull MetaObject metaObject) {
        try {
            LocalDateTime now = LocalDateTime.now();
            Long operator = resolveOperatorId();
            this.strictInsertFill(metaObject, AuditFields.CREATE_TIME, LocalDateTime.class, now);
            this.strictInsertFill(metaObject, AuditFields.UPDATE_TIME, LocalDateTime.class, now);
            if (ObjectUtil.isNotNull(operator)) {
                this.strictInsertFill(metaObject, AuditFields.CREATE_BY, Long.class, operator);
                this.strictInsertFill(metaObject, AuditFields.UPDATE_BY, Long.class, operator);
            }
            Long tenantId = TenantContext.getTenantId();
            if (ObjectUtil.isNotNull(tenantId)) {
                this.strictInsertFill(metaObject, AuditFields.TENANT_ID, Long.class, tenantId);
            }
            this.strictInsertFill(metaObject, AuditFields.DEL_FLAG, Long.class, 0L);
        } catch (Exception e) {
            // P2 修复：挂 cause——原始填充异常链不断（排障锚点）
            throw new FrameworkException(MybatisReason.AUDIT_FILL_FAILED, e.getMessage(), e);
        }
    }

    /**
     * 更新填充：仅更新人/更新时间（createTime/createBy 为 INSERT 语义，更新不碰）。
     *
     * @param metaObject 元对象（非 null）
     */
    @Override
    public void updateFill(@NonNull MetaObject metaObject) {
        try {
            this.strictUpdateFill(metaObject, AuditFields.UPDATE_TIME, LocalDateTime.class, LocalDateTime.now());
            Long operator = resolveOperatorId();
            if (ObjectUtil.isNotNull(operator)) {
                this.strictUpdateFill(metaObject, AuditFields.UPDATE_BY, Long.class, operator);
            }
        } catch (Exception e) {
            // P2 修复：挂 cause——原始填充异常链不断（排障锚点）
            throw new FrameworkException(MybatisReason.AUDIT_FILL_FAILED, e.getMessage(), e);
        }
    }

    /**
     * 操作人解析：actorUserId（人）→ serviceUserId（服务账号）→ null（系统内部/未认证）。
     *
     * @return 操作人 ID 或 null（无身份）
     */
    private Long resolveOperatorId() {
        ExecutionIdentity identity = ExecutionIdentityContext.getIdentity();
        if (ObjectUtil.isNull(identity)) {
            return null;
        }
        return ObjectUtil.defaultIfNull(identity.getActorUserId(), identity.getServiceUserId());
    }
}
