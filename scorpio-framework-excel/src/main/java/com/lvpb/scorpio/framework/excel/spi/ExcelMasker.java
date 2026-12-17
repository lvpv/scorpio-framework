package com.lvpb.scorpio.framework.excel.spi;

/**
 * 脱敏桥。实现由 crypto 在场时的装配类注册；列上有 maskType 但本桥不在时导出失败。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public interface ExcelMasker {

    /**
     * 按类型脱敏。
     *
     * @param maskType 脱敏类型码
     * @param raw      原文
     * @return 脱敏后的文本
     */
    String mask(String maskType, String raw);
}
