package com.lvpb.scorpio.framework.web.jackson;

import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.util.BigNumberSerializer;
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
 * HTTP 通道序列化行为配置（Q-W05；修订 v1.3：Long 阈值序列化，2026-10-30 用户裁决）
 *
 * <p><b>SB 4 / Jackson 3 实测结论：</b>SB 4 的 Jackson 定制扩展点为
 * {@link JsonMapperBuilderCustomizer}（spring-boot-jackson 模块，
 * {@code customize(tools.jackson.databind.json.JsonMapper.Builder)}）——
 * 替代 SB 3 的 {@code Jackson2ObjectMapperBuilderCustomizer}；
 * 旧名 {@code JacksonObjectMapperBuilderCustomizer} 不存在。</p>
 *
 * <p>与 core 的 JsonUtils <b>实例独立、行为常量共享</b>（Q-W05）：本类构建
 * 独立的 {@code scorpio-web-http} 模块注入 HTTP 消息转换器的 JsonMapper；
 * 序列化规则与 JsonUtils 完全对齐（阈值序列化器共享同一 INSTANCE），
 * 时间格式常量引用 {@link CommonConstants#DATE_TIME_PATTERN}（唯一事实源）：</p>
 * <ul>
 *   <li>Long/long/BigInteger → <b>阈值序列化</b>（Forge 生产实证同款，
 *       core {@link BigNumberSerializer}）：JS 安全域 ±2^53-1 内直出数字、
 *       超界转字符串（雪花 ID 防精度丢失）——同一字段 JSON 形态二态，
 *       前端对超界字段按字符串处理（Forge 验证过的配套实践）</li>
 *   <li>LocalDateTime → {@code yyyy-MM-dd HH:mm:ss}（序列化 + 反序列化）</li>
 *   <li>BigDecimal → String（金额防科学计数法/精度丢失；toPlainString 直出，
 *       Forge 同款 ToStringSerializer 语义）</li>
 * </ul>
 *
 * <p>非 HTTP 场景（MQ/日志/工具序列化）仍走 core JsonUtils 单例——两个通道
 * 行为一致、实例互不依赖，HTTP 层不反向污染全局。</p>
 *
 * <p>装配方式：普通 {@code @Configuration}，由
 * {@code ScorpioWebAutoConfiguration} @Import 引入（随 scorpio.web.enabled
 * 整体启停）——本类不进 AutoConfiguration.imports（模块唯一装配入口）。</p>
 *
 * @author lvpb
 */
@Configuration
public class ScorpioWebJacksonConfiguration {

    /**
     * HTTP 通道 JsonMapper 定制器：追加 scorpio-web-http 行为模块
     * （SB 4 自动装配的 JsonMapper 收集全部 JsonMapperBuilderCustomizer）。
     *
     * @return JsonMapperBuilderCustomizer
     */
    @Bean
    public JsonMapperBuilderCustomizer scorpioWebJsonMapperBuilderCustomizer() {
        return builder -> builder.addModule(buildScorpioWebHttpModule());
    }

    /**
     * 构建 scorpio-web-http 行为模块（与 core JsonUtils 规则对齐：阈值序列化
     * 共享 INSTANCE + BigDecimal→String）。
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
     * BigDecimal → JSON 字符串（toPlainString 直出，防科学计数法与精度丢失）
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class BigDecimalToStringSerializer extends ValueSerializer<BigDecimal> {

        /**
         * 无状态单例
         */
        static final BigDecimalToStringSerializer INSTANCE = new BigDecimalToStringSerializer();

        @Override
        public void serialize(@NonNull BigDecimal value, @NonNull JsonGenerator generator, @NonNull SerializationContext context) {
            generator.writeString(value.toPlainString());
        }
    }
}
