package com.lvpb.scorpio.framework.datasource.manager;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import org.jspecify.annotations.NonNull;

/**
 * 数据源切换作用域原语（15 号规格 Q-D05——通用切库原语，租户无感知）
 *
 * <p>try-with-resources 形态的编程式切库：只认 dsKey，不认识"租户"——
 * tenant(F3)/平台数据源管理/手工切库全部组合此原语实现策略。</p>
 *
 * <pre>{@code
 * try (DataSourceScope scope = DataSourceScope.use("tenant_42")) {
 *     // 本块内所有 DB 操作路由 tenant_42 源
 * }
 * }</pre>
 *
 * <p><b>事务边界校验通用化</b>（Forge 坑防护的全场景化）：事务已激活且目标 key
 * 与当前 key 不一致时 fail-fast——"不能在已开启的事务中切换数据源"
 * （切库不生效或路由错乱的隐蔽雷，任何切库场景统一防线，1022 码）。</p>
 *
 * <p>嵌套语义：基于 {@link DynamicDataSourceContextHolder} 的栈式 push/poll，
 * 内层 use 自动嵌套、close 弹栈恢复外层 key。</p>
 *
 * @author lvpb
 */
public final class DataSourceScope implements AutoCloseable {

    /**
     * 目标数据源 key（close 弹栈后语义记录用）
     */
    private final String targetKey;

    /**
     * 私有构造（经 {@link #use(String)} 创建）。
     *
     * @param targetKey 目标 key
     */
    private DataSourceScope(String targetKey) {
        this.targetKey = targetKey;
    }

    /**
     * 切换到目标数据源（栈式嵌套）。
     *
     * @param targetKey 目标数据源 key（dynamic-ds 注册的 dsKey；非 null）
     * @return 作用域（try-with-resources 自动弹栈恢复）
     * @throws FrameworkException 事务已激活且 key 变更时（事务边界防线）
     */
    public static DataSourceScope use(@NonNull String targetKey) {
        String currentKey = DynamicDataSourceContextHolder.peek();
        if (StrUtil.isNotBlank(currentKey) && !ObjectUtil.equal(currentKey, targetKey)
                && org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new FrameworkException(DataSourceReason.TRANSACTION_DATASOURCE_CONFLICT);
        }
        DynamicDataSourceContextHolder.push(targetKey);
        return new DataSourceScope(targetKey);
    }

    /**
     * 弹栈恢复外层 key（嵌套时为外层，顶层时清空回 primary 路由）。
     */
    @Override
    public void close() {
        DynamicDataSourceContextHolder.poll();
    }
}
