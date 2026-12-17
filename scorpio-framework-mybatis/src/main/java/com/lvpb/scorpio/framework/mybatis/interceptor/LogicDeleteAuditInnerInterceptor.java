package com.lvpb.scorpio.framework.mybatis.interceptor;

import java.util.Objects;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import java.sql.Connection;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.jspecify.annotations.NonNull;

/**
 * 逻辑删除时补写 {@code update_by}、{@code update_time}。
 *
 * <p>MyBatis-Plus 把删除改写成 {@code UPDATE ... SET del_flag=id}，不经过 MetaObjectHandler，墓碑行会丢掉更新人和更新时间。
 * 本拦截器识别命令类型为 DELETE 且 SQL 以 UPDATE 开头的语句，在 WHERE 前追加 {@code update_time = CURRENT_TIMESTAMP}；
 * 有操作人时再追加 {@code update_by} 字面量（服务端身份，不是请求参数）。无操作人时只补时间。
 * 操作人取值与 {@link com.lvpb.scorpio.framework.mybatis.handler.AuditMetaObjectHandler} 相同：actorUserId，否则 serviceUserId。</p>
 *
 * <p>只处理框架改写后的逻辑删除。业务自己写的 UPDATE 仍走填充器。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class LogicDeleteAuditInnerInterceptor implements InnerInterceptor {

    /**
     * 墓碑补写：更新时间（SQL 标准关键字，H2/MySQL/PG 通用）
     */
    private static final String UPDATE_TIME_SQL = ", update_time = CURRENT_TIMESTAMP";

    /**
     * 墓碑补写：更新人前缀（操作人 Long 字面量内联在其后——服务端身份值非用户输入，无注入面）
     */
    private static final String UPDATE_BY_SQL_PREFIX = ", update_by = ";

    /**
     * 预编译前改写逻辑删除 UPDATE 的 SET 子句。
     *
     * @param sh                 StatementHandler（非 null）
     * @param connection         连接（非 null）
     * @param transactionTimeout 超时
     */
    @Override
    public void beforePrepare(@NonNull StatementHandler sh, @NonNull Connection connection, Integer transactionTimeout) {
        StatementHandler delegate = PluginUtils.realTarget(sh);
        MetaObject metaObject = SystemMetaObject.forObject(delegate);
        MappedStatement ms = (MappedStatement) metaObject.getValue("delegate.mappedStatement");
        if (ms.getSqlCommandType() != SqlCommandType.DELETE) {
            return;
        }
        BoundSql boundSql = (BoundSql) metaObject.getValue("delegate.boundSql");
        String sql = boundSql.getSql();
        String trimmed = Objects.isNull(sql) ? "" : sql.trim();
        if (trimmed.isEmpty() || !trimmed.regionMatches(true, 0, "UPDATE", 0, "UPDATE".length())) {
            return;
        }
        String rewritten = appendAuditColumns(sql);
        if (!Objects.equals(sql, rewritten)) {
            metaObject.setValue("delegate.boundSql.sql", rewritten);
            log.debug("[scorpio] 墓碑审计补写：{}", ms.getId());
        }
    }

    /**
     * 在最后一个 WHERE 之前追加审计列。
     *
     * @param sql 逻辑删除改写后的 UPDATE 语句
     * @return 补写后的 SQL（无 WHERE 段时原样返回，防御）
     */
    private String appendAuditColumns(String sql) {
        // 取最后一个 WHERE，避免 SET 字面量里的 where 被当成子句边界。
        int whereIdx = lastIndexOfIgnoreCase(sql, " WHERE ");
        if (whereIdx < 0) {
            return sql;
        }
        StringBuilder extra = new StringBuilder(UPDATE_TIME_SQL);
        Long operator = resolveOperatorId();
        if (Objects.nonNull(operator)) {
            extra.append(UPDATE_BY_SQL_PREFIX).append(operator);
        }
        return sql.substring(0, whereIdx) + extra + sql.substring(whereIdx);
    }

    /**
     * 不区分大小写，返回最后一次出现的下标。
     *
     * @param text    原文
     * @param pattern 目标片段（非 null）
     * @return 最后命中下标；未命中 -1
     */
    private static int lastIndexOfIgnoreCase(String text, String pattern) {
        String lower = text.toLowerCase();
        String lowerPattern = pattern.toLowerCase();
        return lower.lastIndexOf(lowerPattern);
    }

    /**
     * 操作人解析（与 AuditMetaObjectHandler 同链：actorUserId → serviceUserId → null）。
     *
     * @return 操作人 ID 或 null
     */
    private Long resolveOperatorId() {
        ExecutionIdentity identity = ExecutionIdentityContext.getIdentity();
        if (Objects.isNull(identity)) {
            return null;
        }
        return Objects.requireNonNullElse(identity.getActorUserId(), identity.getServiceUserId());
    }
}
