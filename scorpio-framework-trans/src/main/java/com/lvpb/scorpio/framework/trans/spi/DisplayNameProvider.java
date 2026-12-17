package com.lvpb.scorpio.framework.trans.spi;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Map;

/**
 * 展示名批量数据源。同一 {@link #type()} 注册多个 Bean 时启动失败。
 *
 * <p>{@code tenantId} 为 null 表示无租户，不得改写成 1。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface DisplayNameProvider {

    /**
     * 类型键，对应 {@code @TranslateField.type}。
     *
     * @return 非空类型键
     */
    String type();

    /**
     * 批量取名。
     *
     * @param ids      已去重的主键
     * @param tenantId 租户；null 表示无租户
     * @return id 到名称；未命中的不放入
     */
    Map<String, String> batchNames(Collection<String> ids, @Nullable Long tenantId);
}
