package com.lvpb.scorpio.framework.datapermission.spi;

import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Collection;

/**
 * 部门子树 SPI（19 号规格——四 SPI 之三；"本部门及以下"OR_G_AND_CHILD 的数据源）
 *
 * <p><b>Q1 裁决</b>：接口返回<b>结构化谓词对象</b>（SqlPredicate）而非固定值集合——
 * 业务默认用 IN 集合展开（部门树小、缓存友好），超大组织树可返回 IN 子查询形态
 * （闭包表实时查）——两种方式接口天然兼容，选择权归业务。</p>
 *
 * <p><b>热路径契约</b>（Q8）：高频调用，实现方自缓存。</p>
 *
 * @author lvpb
 */
public interface OrgClosureProvider {

    /**
     * 构建部门子树谓词（框架传入目标列名，业务决定展开方式）。
     *
     * @param orgIds   用户的部门集（UserInfo.orgIds——可能多部门）
     * @param column   目标列名（表配置的 orgIdColumn——业务拼子查询时使用）
     * @return 谓词对象（IN 集合或 IN 子查询——Q1 兼容形态）
     */
    @NonNull
    SqlPredicate buildOrgSubtreePredicate(@Nullable Collection<Long> orgIds, @NonNull String column);

    /**
     * 简化工厂：集合展开形态（IN 列表——Q1 默认推荐用法）。
     *
     * @param ids 部门集（含自身+全部后代）
     * @return IN 谓词
     */
    static SqlPredicate ofIds(Collection<Long> ids, String column) {
        return SqlPredicate.in(column, ids);
    }

    /**
     * 简化工厂：子查询形态（Q1 兼容用法——闭包表场景）。
     *
     * @param subquery 子查询（不含括号）
     * @return 子查询谓词
     */
    static SqlPredicate ofSubquery(String subquery, String column) {
        return SqlPredicate.inSubquery(column, subquery);
    }
}
