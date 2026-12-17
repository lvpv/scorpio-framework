package com.lvpb.scorpio.framework.mybatis.handler;

import java.util.Objects;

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
 * 审计字段填充。只在字段当前为 null 时写入，业务已赋值的不覆盖。
 *
 * <p>操作人只读 {@link ExecutionIdentityContext}：actorUserId，否则 serviceUserId，再否则不填。不读 {@code UserContext}，没有身份时不写 0。
 * {@code tenantId} 在有租户上下文且实体有该字段时填充，没有上下文则跳过。
 * 填充失败抛 {@link MybatisReason#AUDIT_FILL_FAILED}，不吞掉。</p>
 *
 * @author lvpb
 * @since 2026-11-27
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
            if (Objects.nonNull(operator)) {
                this.strictInsertFill(metaObject, AuditFields.CREATE_BY, Long.class, operator);
                this.strictInsertFill(metaObject, AuditFields.UPDATE_BY, Long.class, operator);
            }
            Long tenantId = TenantContext.getTenantId();
            if (Objects.nonNull(tenantId)) {
                this.strictInsertFill(metaObject, AuditFields.TENANT_ID, Long.class, tenantId);
            }
            this.strictInsertFill(metaObject, AuditFields.DEL_FLAG, Long.class, 0L);
        } catch (Exception e) {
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
            if (Objects.nonNull(operator)) {
                this.strictUpdateFill(metaObject, AuditFields.UPDATE_BY, Long.class, operator);
            }
        } catch (Exception e) {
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
        if (Objects.isNull(identity)) {
            return null;
        }
        return Objects.requireNonNullElse(identity.getActorUserId(), identity.getServiceUserId());
    }
}
