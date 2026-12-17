package com.lvpb.scorpio.framework.trans.mask;

import org.jspecify.annotations.Nullable;

/**
 * 翻译结果脱敏。由 crypto 桥注册，翻译主类不链接脱敏实现类型。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public interface TransMasker {

    /**
     * @param maskType 脱敏类型
     * @param raw      待脱敏文本
     * @return 脱敏后的文本
     */
    @Nullable
    String mask(String maskType, String raw);
}
