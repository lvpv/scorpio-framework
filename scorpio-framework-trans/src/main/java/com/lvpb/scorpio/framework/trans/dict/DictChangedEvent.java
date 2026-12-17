package com.lvpb.scorpio.framework.trans.dict;

import org.jspecify.annotations.Nullable;

/**
 * 字典变更事件。本模块只监听，不发布。
 *
 * <p>写入方在事务提交后发布。监听只清字典缓存，不清展示名缓存。
 * {@code inlineLabels} 不在这条失效链上。</p>
 *
 * @param dictType 变更的字典类型；null 表示全量
 * @author lvpb
 * @since 2026-12-02
 */
public record DictChangedEvent(@Nullable String dictType) {
}
