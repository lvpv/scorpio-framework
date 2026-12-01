package com.lvpb.scorpio.framework.cache.store;

import org.jspecify.annotations.Nullable;

/**
 * 缓存查找结果（hit 与 null 值的分界载体——24 号 Q7 运行件）
 *
 * <p><b>三态语义</b>：{@code hit=true, value=null}——命中空值信封（cacheNull
 * 防穿透的占位条目，调用方直接返回 null 不再执行 loader）；{@code hit=false}——
 * 未命中（执行 loader 回填）。二者不可混淆（旧平台"DB null 不回填"的穿透坑正是
 * 没有这个分界）。</p>
 *
 * @param hit   是否命中（含空值命中）
 * @param value 命中值（空值命中时为 null）
 * @author lvpb
 */
public record CacheLookup(boolean hit, @Nullable Object value) {

    /**
     * 未命中常量。
     */
    private static final CacheLookup MISS = new CacheLookup(false, null);

    /**
     * 未命中。
     *
     * @return 未命中实例
     */
    public static CacheLookup miss() {
        return MISS;
    }

    /**
     * 命中。
     *
     * @param value 命中值（可 null——空值信封命中）
     * @return 命中实例
     */
    public static CacheLookup hit(@Nullable Object value) {
        return new CacheLookup(true, value);
    }
}
