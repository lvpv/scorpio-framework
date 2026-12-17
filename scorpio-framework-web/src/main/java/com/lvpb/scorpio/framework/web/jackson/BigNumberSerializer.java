package com.lvpb.scorpio.framework.web.jackson;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * HTTP 出参 Long/BigInteger 阈值序列化：JS 安全域内出数字，超界出字符串（防雪花 ID 精度丢失）。
 *
 * <p>仅挂在 web Jackson；core {@code JsonUtils} 不做此转换。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class BigNumberSerializer extends ValueSerializer<Number> {

    private static final long MAX_SAFE_INTEGER = 9007199254740991L;
    private static final long MIN_SAFE_INTEGER = -9007199254740991L;

    /** 无状态单例，供 HTTP JsonMapper 模块注册 */
    public static final BigNumberSerializer INSTANCE = new BigNumberSerializer();

    /**
     * 绝对值小于 JS 安全整数时写数字，否则写字符串。
     *
     * @param value     数值
     * @param generator JSON 写出器
     * @param context   序列化上下文
     */
    @Override
    public void serialize(@NonNull Number value, @NonNull JsonGenerator generator,
            @NonNull SerializationContext context) {
        long longValue = value.longValue();
        if (longValue > MIN_SAFE_INTEGER && longValue < MAX_SAFE_INTEGER) {
            generator.writeNumber(longValue);
        } else {
            generator.writeString(value.toString());
        }
    }
}
