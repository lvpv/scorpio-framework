package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * 通过反射调用 DesensitizeService，避免本类链接 crypto 类型。
 *
 * @author lvpb
 */
public final class ReflectiveExcelMasker implements ExcelMasker {

    private final Object service;
    private final Method desensitize;

    /**
     * @param service DesensitizeService 实例
     */
    public ReflectiveExcelMasker(Object service) {
        this.service = service;
        try {
            this.desensitize = service.getClass().getMethod("desensitize", String.class, String.class);
        } catch (NoSuchMethodException ex) {
            throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED, "DesensitizeService 缺少 desensitize 方法", ex);
        }
    }

    @Override
    public String mask(String maskType, String raw) {
        try {
            Object result = desensitize.invoke(service, maskType, raw);
            return result == null ? null : String.valueOf(result);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED, "脱敏失败", cause);
        } catch (IllegalAccessException ex) {
            throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED, "脱敏失败", ex);
        }
    }
}
