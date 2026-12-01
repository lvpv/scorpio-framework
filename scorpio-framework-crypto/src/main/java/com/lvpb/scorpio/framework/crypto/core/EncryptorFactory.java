package com.lvpb.scorpio.framework.crypto.core;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.config.ScorpioCryptoProperties;
import com.lvpb.scorpio.framework.crypto.enums.AsymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import com.lvpb.scorpio.framework.crypto.spi.AsymmetricEncryptor;
import com.lvpb.scorpio.framework.crypto.spi.Digester;
import com.lvpb.scorpio.framework.crypto.spi.SymmetricEncryptor;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 加密器工厂（23 号 Q1——SPI 注册制收集 + 混搭配置驱动）
 *
 * <p><b>注册制</b>（vs 旧平台构造器写死 EnumMap）：实现全部经容器收集、按
 * {@code algorithm()} 码建索引——内置六实现由装配类注册，业务以同码 Bean
 * 覆盖实现（S-Default 姿势），将来自定义算法码随枚举扩展即自动入册。</p>
 *
 * <p><b>启动 fail-fast</b>（构造器三查，S-Fail 精神）：同码多实现 / 配置算法
 * 不受支持 / 默认算法无注册——三者任一命中即启动失败，不带病运行。</p>
 *
 * <p>线程安全：构造后全字段不可变，方法无状态可并发调用。</p>
 *
 * @author lvpb
 */
public class EncryptorFactory {

    /**
     * 对称实现索引（算法码 → 实现）
     */
    private final Map<SymmetricAlgorithm, SymmetricEncryptor> symmetricEncryptors;
    /**
     * 非对称实现索引
     */
    private final Map<AsymmetricAlgorithm, AsymmetricEncryptor> asymmetricEncryptors;
    /**
     * 散列实现索引
     */
    private final Map<HashAlgorithm, Digester> digesters;
    /**
     * 配置默认对称算法（构造期解析校验）
     */
    private final SymmetricAlgorithm defaultSymmetric;
    /**
     * 配置默认非对称算法
     */
    private final AsymmetricAlgorithm defaultAsymmetric;
    /**
     * 配置默认散列算法
     */
    private final HashAlgorithm defaultHash;

    /**
     * 构造索引 + 解析默认（fail-fast 三查在此发生）。
     *
     * @param symmetricEncryptors 对称实现集（容器收集——可空集合合法，解析时落错）
     * @param asymmetricEncryptors 非对称实现集
     * @param digesters            散列实现集
     * @param properties           配置面（三项算法默认）
     */
    public EncryptorFactory(List<SymmetricEncryptor> symmetricEncryptors,
                            List<AsymmetricEncryptor> asymmetricEncryptors,
                            List<Digester> digesters,
                            ScorpioCryptoProperties properties) {
        this.symmetricEncryptors = indexBy(symmetricEncryptors, SymmetricEncryptor::algorithm, "对称");
        this.asymmetricEncryptors = indexBy(asymmetricEncryptors, AsymmetricEncryptor::algorithm, "非对称");
        this.digesters = indexBy(digesters, Digester::algorithm, "散列");
        this.defaultSymmetric = parseSymmetric(properties.getSymmetricAlgorithm());
        this.defaultAsymmetric = parseAsymmetric(properties.getAsymmetricAlgorithm());
        this.defaultHash = parseHash(properties.getHashAlgorithm());
        // 三默认算法实现即刻查验——注册缺失启动期暴露，不带病到运行期
        //（非对称/散列取件方法随密钥协商三件套落地再加工——Q5 留位含算法实现
        //  与注册收集，不含无消费便捷方法；配置非法仍在此 fail-fast。
        //  this. 前缀必须显式——构造器参数同名遮蔽字段，裸名会绑到 List 参数）
        requireRegistered(this.symmetricEncryptors.get(defaultSymmetric), "对称", defaultSymmetric);
        requireRegistered(this.asymmetricEncryptors.get(defaultAsymmetric), "非对称", defaultAsymmetric);
        requireRegistered(this.digesters.get(defaultHash), "散列", defaultHash);
    }

    /**
     * 配置默认的对称加密器（FPC1/字段加密主消费链）。
     *
     * @return 加密器
     */
    public SymmetricEncryptor symmetric() {
        return symmetricEncryptors.get(defaultSymmetric);
    }

    /**
     * 指定算法的对称加密器（租户覆盖算法路径——解析链材料携带）。
     *
     * @param algorithm 算法
     * @return 加密器
     */
    public SymmetricEncryptor symmetric(SymmetricAlgorithm algorithm) {
        return requireRegistered(symmetricEncryptors.get(algorithm), "对称", algorithm);
    }

    /**
     * 默认对称算法（启动自知日志用）。
     *
     * @return 算法
     */
    public SymmetricAlgorithm defaultSymmetricAlgorithm() {
        return defaultSymmetric;
    }

    /**
     * 默认非对称算法。
     *
     * @return 算法
     */
    public AsymmetricAlgorithm defaultAsymmetricAlgorithm() {
        return defaultAsymmetric;
    }

    /**
     * 默认散列算法。
     *
     * @return 算法
     */
    public HashAlgorithm defaultHashAlgorithm() {
        return defaultHash;
    }

    /**
     * 已注册对称算法码集（启动自知/单测断言用）。
     *
     * @return 算法码只读集
     */
    public Set<SymmetricAlgorithm> registeredSymmetric() {
        return Set.copyOf(symmetricEncryptors.keySet());
    }

    /**
     * 已注册非对称算法码集。
     *
     * @return 算法码只读集
     */
    public Set<AsymmetricAlgorithm> registeredAsymmetric() {
        return Set.copyOf(asymmetricEncryptors.keySet());
    }

    /**
     * 已注册散列算法码集。
     *
     * @return 算法码只读集
     */
    public Set<HashAlgorithm> registeredHash() {
        return Set.copyOf(digesters.keySet());
    }

    /**
     * 按算法码建索引（同码多实现 fail-fast）。
     * @param implementations 实现集
     * @param keyGetter 算法码取值
     * @param category 类别名（异常消息）
     * @return 算法码 → 实现索引
     */
    private <A, E> Map<A, E> indexBy(Collection<E> implementations, Function<E, A> keyGetter, String category) {
        Map<A, E> index = new LinkedHashMap<>();
        if (CollUtil.isEmpty(implementations)) {
            return index;
        }
        for (E implementation : implementations) {
            A algorithm = keyGetter.apply(implementation);
            E previous = index.putIfAbsent(algorithm, implementation);
            if (ObjectUtil.isNotNull(previous)) {
                throw new FrameworkException(CryptoReason.ALGORITHM_DUPLICATE,
                        category + "算法 " + algorithm + " 注册了多个实现: "
                                + previous.getClass().getName() + " / " + implementation.getClass().getName(),
                        null);
            }
        }
        return index;
    }

    /**
     * 注册存在性校验（缺失抛 ALGORITHM_NOT_REGISTERED）。
     * @param implementation 实现
     * @param category 类别名
     * @param algorithm 算法码
     * @return 实现
     */
    private <E> E requireRegistered(E implementation, String category, Object algorithm) {
        if (ObjectUtil.isNull(implementation)) {
            throw new FrameworkException(CryptoReason.ALGORITHM_NOT_REGISTERED,
                    category + "算法 " + algorithm + " 的实现未注册——请检查对应 SPI Bean", null);
        }
        return implementation;
    }

    /**
     * 解析对称算法配置（空落默认 SM4；非法 fail-fast）。
     * @param code 配置值
     * @return 算法
     */
    private SymmetricAlgorithm parseSymmetric(String code) {
        try {
            return ObjectUtil.defaultIfNull(SymmetricAlgorithm.fromCode(code), SymmetricAlgorithm.SM4);
        } catch (IllegalArgumentException e) {
            throw invalidAlgorithm("对称", code, e);
        }
    }

    /**
     * 解析非对称算法配置（空落默认 SM2；非法 fail-fast）。
     * @param code 配置值
     * @return 算法
     */
    private AsymmetricAlgorithm parseAsymmetric(String code) {
        try {
            return ObjectUtil.defaultIfNull(AsymmetricAlgorithm.fromCode(code), AsymmetricAlgorithm.SM2);
        } catch (IllegalArgumentException e) {
            throw invalidAlgorithm("非对称", code, e);
        }
    }

    /**
     * 解析散列算法配置（空落默认 SM3；非法 fail-fast）。
     * @param code 配置值
     * @return 算法
     */
    private HashAlgorithm parseHash(String code) {
        try {
            return ObjectUtil.defaultIfNull(HashAlgorithm.fromCode(code), HashAlgorithm.SM3);
        } catch (IllegalArgumentException e) {
            throw invalidAlgorithm("散列", code, e);
        }
    }

    /**
     * 构造配置非法异常。
     * @param category 类别名
     * @param code 非法配置值
     * @param cause 根因
     * @return 异常
     */
    private FrameworkException invalidAlgorithm(String category, String code, IllegalArgumentException cause) {
        return new FrameworkException(CryptoReason.ALGORITHM_CONFIG_INVALID,
                category + "算法配置不受支持: " + code, cause);
    }
}
