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
 * 受管缓存参数化信封 codec（24 号 Q7——声明类型反序列化，类型信息零落盘）
 *
 * <p><b>与官方 Jackson3Codec 的关系</b>（批 2 实测修正）：官方类仅支持
 * Class/TypeReference 构造，而 TypeReference 只有 protected 无参构造（匿名子类
 * 姿势）——动态参数化信封（CacheEntry&lt;声明值类型&gt;）无法表达；故回归 Q7 原案
 * 自写 BaseCodec 子类，语义不变：序列化/反序列化按<b>参数化信封 JavaType</b>，
 * Redis 中只有 JSON 数据无任何类型标记。</p>
 *
 * <p><b>三面赢</b>（Q7 裁决原文）：攻击面=声明类型白名单（塞恶意类型读不出）；
 * 类名重构不炸旧缓存（Jackson 宽松字段兼容）；泛型全程保真（无需 forge 的
 * 读后 convertValue 二次恢复）。</p>
 *
 * <p>每缓存定义一个实例（构造时固化信封 JavaType）；线程安全（mapper 与
 * JavaType 不可变，方法无状态）。</p>
 *
 * @author lvpb
 */
public class TypedCacheCodec extends BaseCodec {

    private final ObjectMapper mapper;
    private final JavaType envelopeType;

    /**
     * 构造参数化信封类型。
     *
     * @param mapper    Jackson 3 mapper（模块内统一构建——时间支持 Jackson 3 已内建）
     * @param valueType 该缓存的声明值类型（方法签名/注册时给定——Q7 声明类型）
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
