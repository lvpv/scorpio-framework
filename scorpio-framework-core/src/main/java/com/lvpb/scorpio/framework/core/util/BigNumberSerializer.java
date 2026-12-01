package com.lvpb.scorpio.framework.core.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * Long/BigInteger 阈值序列化：JS 安全域内出数字，超界出字符串。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class BigNumberSerializer extends ValueSerializer<Number> {

    private static final long MAX_SAFE_INTEGER = 9007199254740991L;
    private static final long MIN_SAFE_INTEGER = -9007199254740991L;

    public static final BigNumberSerializer INSTANCE = new BigNumberSerializer();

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
