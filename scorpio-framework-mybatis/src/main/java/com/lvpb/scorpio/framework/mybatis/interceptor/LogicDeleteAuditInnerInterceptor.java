package com.lvpb.scorpio.framework.mybatis.interceptor;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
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
 * 墓碑审计补写拦截器（14 号规格 Q-M06，超越 Forge 缺陷的原创组件）
 *
 * <p><b>问题</b>：MP 原生逻辑删除是 SQL 改写——{@code removeById} 变为
 * {@code UPDATE t SET del_flag=id WHERE id=? AND del_flag=0}，<b>不走
 * MetaObjectHandler 填充</b>——墓碑行丢失 update_by/update_time（谁删的、什么时候
 * 删的，审计断链）。Forge 未处理此缺陷（其墓碑行无删除人）。</p>
 *
 * <p><b>机制</b>：StatementHandler 预编译前识别被逻辑删除改写的语句
 * （判定：{@code SqlCommandType==DELETE} 且 SQL 以 UPDATE 开头——物理删除不满足），
 * 在 SET 子句末尾补写：</p>
 * <ul>
 *   <li>{@code update_time = CURRENT_TIMESTAMP}（SQL 标准关键字，H2/MySQL/PG 通用）；</li>
 *   <li>{@code update_by = <操作人>}——操作人为服务端身份 Long 值<b>字面量内联</b>
 *       （非用户输入无注入面；避免操纵 parameterMappings 的复杂度）；
 *       无操作人（F2 中间态/系统内部）时只补时间。</li>
 * </ul>
 *
 * <p>操作人取值链与 {@code AuditMetaObjectHandler} 一致（单一权威源，Q-M05）。
 * 边界：仅覆盖 MP 内置逻辑删除方法的改写产物；业务自写 UPDATE 不受影响（走填充器）。
 * 14 号校准点③——实现期以 H2 实测改写正确性。</p>
 *
 * @author lvpb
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
        if (StrUtil.isBlank(sql) || !StrUtil.startWithIgnoreCase(StrUtil.trim(sql), "UPDATE")) {
            return;
        }
        String rewritten = appendAuditColumns(sql);
        if (!ObjectUtil.equal(sql, rewritten)) {
            metaObject.setValue("delegate.boundSql.sql", rewritten);
            log.debug("[scorpio] 墓碑审计补写：{}", ms.getId());
        }
    }

    /**
     * 在 SET 子句末尾（第一个 WHERE 之前）追加审计列。
     *
     * @param sql 逻辑删除改写后的 UPDATE 语句
     * @return 补写后的 SQL（无 WHERE 段时原样返回，防御）
     */
    private String appendAuditColumns(String sql) {
        // 41 号遗留⑥：WHERE 定位脆弱——原 indexOfIgnoreCase 取首个 " WHERE "，
        // SET 值含字符串字面量 " where "（如备注列）或列名含 where 子串时错切，
        // 审计列被补进字面量中间产生语法错误。UPDATE 语句的 WHERE 子句在
        // 结构上位于 SET 段之后——取最后一个命中（lastIndexOf 语义）越过全部
        // SET 值再切（多级子查询里业务侧再无 WHERE 顶层出现：MP 改写产物
        // 的 WHERE 是顶层唯一）。str × lower 双扫避免 String.toLowerCase 中间量。
        int whereIdx = lastIndexOfIgnoreCase(sql, " WHERE ");
        if (whereIdx < 0) {
            return sql;
        }
        StringBuilder extra = new StringBuilder(UPDATE_TIME_SQL);
        Long operator = resolveOperatorId();
        if (ObjectUtil.isNotNull(operator)) {
            extra.append(UPDATE_BY_SQL_PREFIX).append(operator);
        }
        return sql.substring(0, whereIdx) + extra + sql.substring(whereIdx);
    }

    /**
     * 不区分大小写的最后命中（手写——Hutool StrUtil 无对应 API）。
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
        if (ObjectUtil.isNull(identity)) {
            return null;
        }
        return ObjectUtil.defaultIfNull(identity.getActorUserId(), identity.getServiceUserId());
    }
}
