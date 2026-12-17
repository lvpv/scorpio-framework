package com.lvpb.scorpio.framework.web.jackson;

import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * HTTP 消息转换器的 Jackson 行为。Long 超出 JS 安全整数时转字符串，只作用于本通道。
 *
 * <p>Long、long、BigInteger 走 {@link BigNumberSerializer}；LocalDateTime 使用
 * {@link CommonConstants#DATE_TIME_PATTERN}；BigDecimal 使用 {@code toPlainString}。
 * 过滤器里手写响应体若要同一规则，使用本通道的 ObjectMapper，不要用 core {@code JsonUtils}。</p>
 *
 * <p>由 {@code ScorpioWebAutoConfiguration} 导入，随 {@code scorpio.web.enabled} 启停。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Configuration
public class ScorpioWebJacksonConfiguration {

    /**
     * HTTP 通道 JsonMapper 定制器。
     *
     * @return JsonMapperBuilderCustomizer
     */
    @Bean
    public JsonMapperBuilderCustomizer scorpioWebJsonMapperBuilderCustomizer() {
        return builder -> builder.addModule(buildScorpioWebHttpModule());
    }

    /**
     * 构建 scorpio-web-http 行为模块。
     *
     * @return SimpleModule
     */
    private SimpleModule buildScorpioWebHttpModule() {
        SimpleModule module = new SimpleModule("scorpio-web-http");
        module.addSerializer(Long.class, BigNumberSerializer.INSTANCE);
        module.addSerializer(Long.TYPE, BigNumberSerializer.INSTANCE);
        module.addSerializer(java.math.BigInteger.class, BigNumberSerializer.INSTANCE);
        module.addSerializer(BigDecimal.class, BigDecimalToStringSerializer.INSTANCE);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(CommonConstants.DATE_TIME_PATTERN);
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return module;
    }

    /**
     * BigDecimal → JSON 字符串（toPlainString）。
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class BigDecimalToStringSerializer extends ValueSerializer<BigDecimal> {

        /** 无状态单例 */
        static final BigDecimalToStringSerializer INSTANCE = new BigDecimalToStringSerializer();

        /**
         * 用 {@code toPlainString} 写出，避免科学计数法。
         *
         * @param value     数值
         * @param generator JSON 写出器
         * @param context   序列化上下文
         */
        @Override
        public void serialize(@NonNull BigDecimal value, @NonNull JsonGenerator generator,
                @NonNull SerializationContext context) {
            generator.writeString(value.toPlainString());
        }
    }
}
