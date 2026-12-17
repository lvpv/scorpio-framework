package com.lvpb.scorpio.framework.cache.codec;

import com.lvpb.scorpio.framework.cache.store.CacheEntry;
import io.netty.buffer.Unpooled;
import org.redisson.client.codec.BaseCodec;
import org.redisson.client.codec.StringCodec;
import org.redisson.client.protocol.Decoder;
import org.redisson.client.protocol.Encoder;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Type;

/**
 * 受管缓存参数化信封 codec（声明类型反序列化，类型信息零落盘）
 *
 * <p>每缓存定义一个实例（构造时固化信封 JavaType）；线程安全（mapper 与
 * JavaType 不可变，方法无状态）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class TypedCacheCodec extends BaseCodec {

    private final ObjectMapper mapper;
    private final JavaType envelopeType;

    /**
     * 构造参数化信封类型。
     *
     * @param mapper    Jackson 3 mapper（模块内统一构建——时间支持 Jackson 3 已内建）
     * @param valueType 该缓存的声明值类型（方法签名/注册时给定）
     */
    public TypedCacheCodec(ObjectMapper mapper, Type valueType) {
        this.mapper = mapper;
        this.envelopeType = mapper.getTypeFactory().constructParametricType(
                CacheEntry.class, mapper.getTypeFactory().constructType(valueType));
    }

    /**
     * 值解码（按参数化信封类型——value 字段按声明类型保真还原）。
     *
     * @return 解码器
     */
    @Override
    public Decoder<Object> getValueDecoder() {
        return (buf, state) -> {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return mapper.readValue(bytes, envelopeType);
        };
    }

    /**
     * 值编码（JSON 序列化——无类型标记落盘）。
     *
     * @return 编码器
     */
    @Override
    public Encoder getValueEncoder() {
        return value -> Unpooled.wrappedBuffer(mapper.writeValueAsBytes(value));
    }

    /**
     * Map 值面转发值 codec（RMapCache 结构值通道与值通道一致）。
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
     * Map key 面（物理 key 为 String——StringCodec 显式）。
     *
     * @return String 解码器
     */
    @Override
    public Decoder<Object> getMapKeyDecoder() {
        return StringCodec.INSTANCE.getValueDecoder();
    }

    /**
     * Map key 编码（String）。
     *
     * @return String 编码器
     */
    @Override
    public Encoder getMapKeyEncoder() {
        return StringCodec.INSTANCE.getValueEncoder();
    }

    /**
     * 类加载器（Codec 契约——默认实现）。
     *
     * @return 当前类加载器
     */
    @Override
    public ClassLoader getClassLoader() {
        return getClass().getClassLoader();
    }
}