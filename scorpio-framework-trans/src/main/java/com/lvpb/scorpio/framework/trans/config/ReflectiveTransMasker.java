package com.lvpb.scorpio.framework.trans.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.mask.TransMasker;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * 反射调用脱敏服务，本类不链接 crypto 类型。
 *
 * @author lvpb
 */
public final class ReflectiveTransMasker implements TransMasker {

    private final Object service;
    private final Method desensitize;

    /**
     * @param service 带 {@code desensitize(String, String)} 的实例
     */
    public ReflectiveTransMasker(Object service) {
        this.service = service;
        try {
            this.desensitize = service.getClass().getMethod("desensitize", String.class, String.class);
        } catch (NoSuchMethodException ex) {
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "脱敏服务缺少 desensitize 方法", ex);
        }
    }

    @Override
    public @Nullable String mask(String maskType, String raw) {
        try {
            Object result = desensitize.invoke(service, maskType, raw);
            return result == null ? null : String.valueOf(result);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            if (cause instanceof FrameworkException framework) {
                throw framework;
            }
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "脱敏失败", cause);
        } catch (IllegalAccessException ex) {
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "脱敏失败", ex);
        }
    }
}
