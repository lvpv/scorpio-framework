package com.lvpb.scorpio.framework.mybatis.interceptor;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

/**
 * COUNT(1) 分页拦截器（14 号规格 Q-M07，吸收 Forge 实证）
 *
 * <p>MyBatis-Plus 默认生成 {@code SELECT COUNT(*)}。在包含较深嵌套条件的查询中，
 * 项目使用的 JSqlParser 可能无法解析该 count SQL（错误通常定位到
 * {@code SELECT COUNT(} 的左括号）；{@code COUNT(1)} 语义相同，且可被行级改写类
 * 拦截器（F3 租户 / F4 数据权限对 count SQL 的二次改写）稳定解析。</p>
 *
 * <p>本类为<b>兼容性补丁而非性能优化</b>（Forge 生产踩坑实证，非理论推演）；
 * 后续 jsqlparser 修复后可移除。</p>
 *
 * @author lvpb
 */
public class CountOnePaginationInnerInterceptor extends PaginationInnerInterceptor {

    /**
     * 生成 count SQL 后做 COUNT(*) → COUNT(1) 替换。
     *
     * @param page 分页对象（非 null）
     * @param sql  原始 SQL（非 null）
     * @return count SQL
     */
    @Override
    public String autoCountSql(IPage<?> page, String sql) {
        String countSql = super.autoCountSql(page, sql);
        return replaceCountStar(countSql);
    }

    /**
     * 前缀替换：SELECT COUNT(*) → SELECT COUNT(1)。
     *
     * @param countSql count SQL
     * @return 替换后的 SQL（原文为空或非该形态时原样返回）
     */
    private String replaceCountStar(String countSql) {
        if (StrUtil.isBlank(countSql)) {
            return countSql;
        }
        String prefix = "SELECT COUNT(*)";
        if (countSql.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return "SELECT COUNT(1)" + countSql.substring(prefix.length());
        }
        return countSql;
    }
}
