package com.lvpb.scorpio.framework.cache.codec;

import com.lvpb.scorpio.framework.cache.message.CacheInvalidationMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.redisson.client.codec.BaseCodec;
import org.redisson.client.codec.StringCodec;
import org.redisson.client.handler.State;
import org.redisson.client.protocol.Decoder;
import org.redisson.client.protocol.Encoder;
import tools.jackson.databind.ObjectMapper;

/**
 * MULTI 广播消息 codec（消息通道独立 codec）
 *
 * <p><b>与 TypedCacheCodec 的分界</b>：信封 codec 的 envelopeType 是参数化
 * {@code CacheEntry<声明值类型>}——序列化广播消息会按信封 schema 走；消息类型 {@link CacheInvalidationMessage} 编译期
 * 固定，本 codec 直按其类型编解码（官方 Jackson3Codec implements JsonCodec
 * 非 Codec 接口不能进 getTopic——自写 20 行等价实现）。</p>
 *
 * <p>线程安全：mapper 不可变，方法无状态。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class CacheMessageCodec extends BaseCodec {

    private final ObjectMapper mapper;

    /**
     * 构造注入。
     *
     * @param mapper Jackson 3 mapper（与受管通道同源装配）
     */
    public CacheMessageCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 消息解码（按消息类型）。
     *
     * @return 解码器
     */
    @Override
    public Decoder<Object> getValueDecoder() {
        return new Decoder<Object>() {
            /**
             * 把失效广播解码为消息。
             *
             * @param buf 字节
             * @param state 解码状态
             * @return 失效消息
             */
            @Override
            public Object decode(ByteBuf buf, State state) {
                byte[] bytes = new byte[buf.readableBytes()];
                buf.readBytes(bytes);
                return mapper.readValue(bytes, CacheInvalidationMessage.class);
            }
        };
    }

    /**
     * 消息编码。
     *
     * @return 编码器
     */
    @Override
    public Encoder getValueEncoder() {
        return new Encoder() {
            /**
             * 把失效消息编码为字节。
             *
             * @param message 失效消息
             * @return 字节缓冲
             */
            @Override
            public ByteBuf encode(Object message) {
                return Unpooled.wrappedBuffer(mapper.writeValueAsBytes(message));
            }
        };
    }

    /**
     * Map 值面转发值通道。
     *
     * @return 值解码器
     */
    @Override
    public Decoder<Object> getMapValueDecoder() {
        return getValueDecoder();
    }

    /**
     * Map 值编码转发。
     *
     * @return 值编码器
     */
    @Override
    public Encoder getMapValueEncoder() {
        return getValueEncoder();
    }

    /**
     * Map key 面（通道名 String）。
     *
     * @return String 解码器
     */
    @Override
    public Decoder<Object> getMapKeyDecoder() {
        return StringCodec.INSTANCE.getValueDecoder();
    }

    /**
     * Map key 编码。
     *
     * @return String 编码器
     */
    @Override
    public Encoder getMapKeyEncoder() {
        return StringCodec.INSTANCE.getValueEncoder();
    }

    /**
     * 类加载器（Codec 契约）。
     *
     * @return 当前类加载器
     */
    @Override
    public ClassLoader getClassLoader() {
        return getClass().getClassLoader();
    }
}