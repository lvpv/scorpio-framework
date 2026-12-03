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
 * HTTP 通道序列化行为配置（Q-W05；Long 阈值仅本通道，2026-12-04 与 JsonUtils 分治）。
 *
 * <p>SB 4 / Jackson 3：扩展点为 {@link JsonMapperBuilderCustomizer}。</p>
 *
 * <ul>
 *   <li>Long/long/BigInteger → {@link BigNumberSerializer}（JS 安全域）</li>
 *   <li>LocalDateTime → {@code yyyy-MM-dd HH:mm:ss}（{@link CommonConstants#DATE_TIME_PATTERN}）</li>
 *   <li>BigDecimal → String（toPlainString）</li>
 * </ul>
 *
 * <p>Filter 手写响应体若需同策略，应使用本通道 ObjectMapper，勿依赖 core JsonUtils。</p>
 *
 * <p>由 {@code ScorpioWebAutoConfiguration} {@code @Import}；随 {@code scorpio.web.enabled} 启停。</p>
 *
 * @author lvpb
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

        @Override
        public void serialize(@NonNull BigDecimal value, @NonNull JsonGenerator generator,
                @NonNull SerializationContext context) {
            generator.writeString(value.toPlainString());
        }
    }
}
