package com.lvpb.scorpio.framework.mybatis.interceptor;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.util.StringUtils;

/**
 * 分页 count 使用 {@code COUNT(1)}，不用 {@code COUNT(*)}。
 *
 * <p>嵌套条件较深时，{@code COUNT(*)} 可能无法被后面的行级改写拦截器解析。{@code COUNT(1)} 语义相同，且能被解析。</p>
 *
 * @author lvpb
 * @since 2026-11-27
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
        if (!StringUtils.hasText(countSql)) {
            return countSql;
        }
        String prefix = "SELECT COUNT(*)";
        if (countSql.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return "SELECT COUNT(1)" + countSql.substring(prefix.length());
        }
        return countSql;
    }
}
