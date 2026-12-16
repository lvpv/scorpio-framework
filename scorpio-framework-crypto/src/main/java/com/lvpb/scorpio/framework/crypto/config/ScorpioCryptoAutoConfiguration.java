package com.lvpb.scorpio.framework.crypto.config;

import com.lvpb.scorpio.framework.core.contract.TextEncryptor;
import com.lvpb.scorpio.framework.crypto.asym.RsaEncryptor;
import com.lvpb.scorpio.framework.crypto.asym.Sm2Encryptor;
import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import com.lvpb.scorpio.framework.crypto.core.AesGcmEncryptor;
import com.lvpb.scorpio.framework.crypto.core.EncryptorFactory;
import com.lvpb.scorpio.framework.crypto.core.Sm4Encryptor;
import com.lvpb.scorpio.framework.crypto.desensitize.AddressDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.BankCardDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.CarLicenseDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeSerializer;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeStrategyFactory;
import com.lvpb.scorpio.framework.crypto.desensitize.EmailDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.IdCardDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.NameDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.PasswordDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.desensitize.PhoneDesensitizeStrategy;
import com.lvpb.scorpio.framework.crypto.digest.Sha256Digester;
import com.lvpb.scorpio.framework.crypto.digest.Sm3Digester;
import com.lvpb.scorpio.framework.crypto.key.GlobalKeySource;
import com.lvpb.scorpio.framework.crypto.key.KeyResolutionChain;
import com.lvpb.scorpio.framework.crypto.key.TenantKeySource;
import com.lvpb.scorpio.framework.crypto.migration.DefaultPersistentCryptoMigrator;
import com.lvpb.scorpio.framework.crypto.migration.PersistentCryptoMigrator;
import com.lvpb.scorpio.framework.crypto.persistence.Fpc1TextEncryptor;
import com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService;
import com.lvpb.scorpio.framework.crypto.spi.AsymmetricEncryptor;
import com.lvpb.scorpio.framework.crypto.spi.CryptoKeyEnvelope;
import com.lvpb.scorpio.framework.crypto.spi.CryptoKeyProvider;
import com.lvpb.scorpio.framework.crypto.spi.Digester;
import com.lvpb.scorpio.framework.crypto.spi.KeySource;
import com.lvpb.scorpio.framework.crypto.spi.SymmetricEncryptor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.util.stream.Collectors;

/**
 * crypto 模块自动装配（23 号规格——Q1~Q9 九项裁决落码）
 *
 * <p><b>SPI 归属声明</b>（CONVENTIONS 5.2 纪律）：</p>
 * <ul>
 *   <li>{@code SymmetricEncryptor/AsymmetricEncryptor/Digester} —— <b>S-Default</b>：
 *       六内置实现（Sm4/AesGcm/Rsa/Sm2/Sm3/Sha256），业务以同码 Bean 覆盖即换实现</li>
 *   <li>{@code CryptoKeyProvider} —— <b>S-Optional</b>：租户密钥 SPI（单 Bean 语义）；
 *       未注册走全局兜底属正常业务态，注册后经信封解包（主密钥须配置——fail-fast）</li>
 *   <li>{@code KeySource} —— <b>S-Optional 扩展点</b>：密钥解析链源；将来密钥协商
 *       三件套以 ORDER_SESSION(100) 注册即插链头（Q5 留位——零改造）</li>
 * </ul>
 *
 * <p><b>密码散列</b>：本模块注册默认 {@code PasswordEncoder}（BCrypt）；auth 侧
 * {@code ConditionalOnMissingBean} 兜底，并在启动期把实现灌入 PasswordHasher holder。</p>
 *
 * <p><b>密钥自举</b>：master-key/global-key 未显式配置时经 EPP
 * （{@link CryptoSecretEnvironmentPostProcessor}）首启生成注入——先于本装配执行。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = CryptoConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioCryptoProperties.class)
public class ScorpioCryptoAutoConfiguration implements SmartInitializingSingleton {

    /**
     * 应用上下文（启动自知日志取 Bean 用）
     */
    private final ApplicationContext applicationContext;
    /**
     * 租户密钥 SPI Provider（惰性收集——无注册时零触发）
     */
    private final ObjectProvider<CryptoKeyProvider> keyProviders;
    /**
     * 配置面
     */
    private final ScorpioCryptoProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文（启动自知日志取 Bean 用）
     * @param keyProviders        租户密钥 SPI Provider（惰性——无注册时不触发）
     * @param properties          配置面
     */
    public ScorpioCryptoAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                          ObjectProvider<CryptoKeyProvider> keyProviders,
                                          ScorpioCryptoProperties properties) {
        this.applicationContext = applicationContext;
        this.keyProviders = keyProviders;
        this.properties = properties;
    }

    // ==================== 算法层六内置实现（S-Default——业务可同码覆盖） ====================

    /**
     * SM4 对称加密器（CBC + 随机 IV——规避 forge 坑② ECB）。
     *
     * @return 加密器
     */
    @Bean
    @ConditionalOnMissingBean(Sm4Encryptor.class)
    public Sm4Encryptor sm4Encryptor() {
        return new Sm4Encryptor();
    }

    /**
     * AES-GCM 对称加密器（认证加密——密文被篡改即解密失败）。
     *
     * @return 加密器
     */
    @Bean
    @ConditionalOnMissingBean(AesGcmEncryptor.class)
    public AesGcmEncryptor aesGcmEncryptor() {
        return new AesGcmEncryptor();
    }

    /**
     * RSA 非对称加密器（国际栈）。
     *
     * @return 加密器
     */
    @Bean
    @ConditionalOnMissingBean(RsaEncryptor.class)
    public RsaEncryptor rsaEncryptor() {
        return new RsaEncryptor();
    }

    /**
     * SM2 非对称加密器（国密栈——密钥协商 Q5 将来消费）。
     *
     * @return 加密器
     */
    @Bean
    @ConditionalOnMissingBean(Sm2Encryptor.class)
    public Sm2Encryptor sm2Encryptor() {
        return new Sm2Encryptor();
    }

    /**
     * SM3 散列器（国密栈）。
     *
     * @return 散列器
     */
    @Bean
    @ConditionalOnMissingBean(Sm3Digester.class)
    public Sm3Digester sm3Digester() {
        return new Sm3Digester();
    }

    /**
     * SHA-256 散列器（国际栈）。
     *
     * @return 散列器
     */
    @Bean
    @ConditionalOnMissingBean(Sha256Digester.class)
    public Sha256Digester sha256Digester() {
        return new Sha256Digester();
    }

    // ==================== 工厂与密钥设施 ====================

    /**
     * 加密器工厂（SPI 注册制收集 + 混搭配置驱动——构造期 fail-fast 三查）。
     *
     * @param symmetricEncryptors  对称实现集（容器收集）
     * @param asymmetricEncryptors  非对称实现集
     * @param digesters             散列实现集
     * @return 工厂
     */
    @Bean
    @ConditionalOnMissingBean
    public EncryptorFactory encryptorFactory(
            ObjectProvider<SymmetricEncryptor> symmetricEncryptors,
            ObjectProvider<AsymmetricEncryptor> asymmetricEncryptors,
            ObjectProvider<Digester> digesters) {
        return new EncryptorFactory(
                symmetricEncryptors.orderedStream().toList(),
                asymmetricEncryptors.orderedStream().toList(),
                digesters.orderedStream().toList(),
                properties);
    }

    /**
     * 信封加密器（全局主密钥承载——未配置时 isReady=false，租户密钥隔离不可用）。
     *
     * @return 信封加密器
     */
    @Bean
    @ConditionalOnMissingBean
    public CryptoKeyEnvelope cryptoKeyEnvelope() {
        return new CryptoKeyEnvelope(properties.getMasterKey());
    }

    /**
     * 租户密钥源（内置链位 200）。
     *
     * @param envelope 信封加密器
     * @return 租户源（业务未注册 Provider 时内部为 null——链下走全局兜底）
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantKeySource tenantKeySource(CryptoKeyEnvelope envelope) {
        return new TenantKeySource(keyProviders.getIfAvailable(), envelope);
    }

    /**
     * 全局默认密钥源（内置链位 300——配置面 global-key 兜底）。
     *
     * @return 全局源
     */
    @Bean
    @ConditionalOnMissingBean
    public GlobalKeySource globalKeySource() {
        return new GlobalKeySource(properties);
    }

    /**
     * 密钥解析链（全部源按 Ordered 排序收集——将来自定义源自动入链）。
     *
     * @param sources 源 Provider
     * @return 解析链
     */
    @Bean
    @ConditionalOnMissingBean
    public KeyResolutionChain keyResolutionChain(ObjectProvider<KeySource> sources) {
        return new KeyResolutionChain(sources.orderedStream().toList());
    }

    // ==================== FPC1 持久化（23 号 Q4 裁决 B） ====================

    /**
     * FPC1 版本化持久化服务（双读五分支 + reencrypt 迁移原语）。
     *
     * @param factory    加密器工厂
     * @param chain      密钥解析链
     * @param properties 配置面
     * @return 版本化服务
     */
    @Bean
    @ConditionalOnMissingBean
    public VersionedPersistentCryptoService versionedPersistentCryptoService(
            EncryptorFactory factory, KeyResolutionChain chain, ScorpioCryptoProperties properties) {
        return new VersionedPersistentCryptoService(factory, chain, properties);
    }

    /**
     * core TextEncryptor 契约承载（11 号 R1-13 兑现——mybatis 经 ObjectProvider
     * 收集，两模块互不相识只指向 core；业务可覆盖 Bean 换实现）。
     *
     * @param service 版本化服务
     * @return TextEncryptor 实现
     */
    @Bean
    @ConditionalOnMissingBean(TextEncryptor.class)
    public Fpc1TextEncryptor fpc1TextEncryptor(VersionedPersistentCryptoService service) {
        return new Fpc1TextEncryptor(service);
    }

    /**
     * 迁移 SPI 默认实现（值级 inventory/execute——编排归业务四件事）。
     *
     * @param service 版本化服务
     * @return 迁移器
     */
    @Bean
    @ConditionalOnMissingBean(PersistentCryptoMigrator.class)
    public PersistentCryptoMigrator persistentCryptoMigrator(VersionedPersistentCryptoService service) {
        return new DefaultPersistentCryptoMigrator(service);
    }

    // ==================== 脱敏（23 号 Q8 裁决——内置八策略注册制 + CUSTOM 参数化） ====================

    /**
     * 手机号脱敏策略（内置——业务同码 Bean 可覆盖）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(PhoneDesensitizeStrategy.class)
    public PhoneDesensitizeStrategy phoneDesensitizeStrategy() {
        return new PhoneDesensitizeStrategy();
    }

    /**
     * 身份证号脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(IdCardDesensitizeStrategy.class)
    public IdCardDesensitizeStrategy idCardDesensitizeStrategy() {
        return new IdCardDesensitizeStrategy();
    }

    /**
     * 邮箱脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(EmailDesensitizeStrategy.class)
    public EmailDesensitizeStrategy emailDesensitizeStrategy() {
        return new EmailDesensitizeStrategy();
    }

    /**
     * 银行卡号脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(BankCardDesensitizeStrategy.class)
    public BankCardDesensitizeStrategy bankCardDesensitizeStrategy() {
        return new BankCardDesensitizeStrategy();
    }

    /**
     * 姓名脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(NameDesensitizeStrategy.class)
    public NameDesensitizeStrategy nameDesensitizeStrategy() {
        return new NameDesensitizeStrategy();
    }

    /**
     * 地址脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(AddressDesensitizeStrategy.class)
    public AddressDesensitizeStrategy addressDesensitizeStrategy() {
        return new AddressDesensitizeStrategy();
    }

    /**
     * 密码脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(PasswordDesensitizeStrategy.class)
    public PasswordDesensitizeStrategy passwordDesensitizeStrategy() {
        return new PasswordDesensitizeStrategy();
    }

    /**
     * 车牌号脱敏策略（内置）。
     *
     * @return 策略
     */
    @Bean
    @ConditionalOnMissingBean(CarLicenseDesensitizeStrategy.class)
    public CarLicenseDesensitizeStrategy carLicenseDesensitizeStrategy() {
        return new CarLicenseDesensitizeStrategy();
    }

    /**
     * 脱敏策略工厂（注册制收集内置八 + 业务自定义——同码多实现启动即炸）。
     *
     * @param strategies 全部策略 Bean
     * @return 工厂
     */
    @Bean
    @ConditionalOnMissingBean
    public DesensitizeStrategyFactory desensitizeStrategyFactory(ObjectProvider<DesensitizeStrategy> strategies) {
        return new DesensitizeStrategyFactory(strategies.orderedStream().toList());
    }

    /**
     * 脱敏编程式门面（Q8-Ext 2026-11-02——低代码配置驱动的动态脱敏入口：
     * 注入即用，类型码/参数集两重载；注解静态通道另行独立，互不干扰）。
     *
     * @param factory 策略工厂
     * @return 门面服务
     */
    @Bean
    @ConditionalOnMissingBean
    public DesensitizeService desensitizeService(DesensitizeStrategyFactory factory) {
        return new DesensitizeService(factory);
    }

    /**
     * 默认密码散列（core PasswordEncoder 契约——业务可覆盖换 Argon2 等）。
     *
     * @return BCrypt 实现
     */
    @Bean
    @ConditionalOnMissingBean(com.lvpb.scorpio.framework.core.contract.PasswordEncoder.class)
    public com.lvpb.scorpio.framework.core.contract.PasswordEncoder scorpioPasswordEncoder() {
        return com.lvpb.scorpio.framework.crypto.password.BcryptPasswordEncoder.instance();
    }

    /**
     * 启动自知日志（算法混搭态 + 信封就绪态 + 解析链构成 + 脱敏注册态——异常态在此
     * 暴露而非运行期盲查）+ 脱敏持有器注入（序列化器静态通道——先于首次 HTTP 序列化）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (properties.isBootstrapEnabled()) {
            java.util.List<String> profiles = java.util.Arrays.asList(
                    applicationContext.getEnvironment().getActiveProfiles());
            boolean prodish = profiles.stream().anyMatch(p ->
                    "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
            if (prodish) {
                log.warn("[scorpio][crypto] bootstrapEnabled=true 且 activeProfile 含 prod/production："
                        + "多实例自举密钥可能不一致，生产请关闭自举并注入 CryptoKeyProvider");
            }
        }

        EncryptorFactory factory = applicationContext.getBean(EncryptorFactory.class);
        CryptoKeyEnvelope envelope = applicationContext.getBean(CryptoKeyEnvelope.class);
        KeyResolutionChain chain = applicationContext.getBean(KeyResolutionChain.class);
        DesensitizeStrategyFactory desensitizeFactory = applicationContext.getBean(DesensitizeStrategyFactory.class);
        DesensitizeSerializer.hold(desensitizeFactory);
        String chainDescription = chain.sources().stream()
                .map(source -> source.getClass().getSimpleName() + "(" + source.getOrder() + ")")
                .collect(Collectors.joining(" → "));
        int registered = factory.registeredSymmetric().size()
                + factory.registeredAsymmetric().size()
                + factory.registeredHash().size();
        log.info("[scorpio] crypto 已装配（对称 {} | 非对称 {} | 散列 {} | 实现注册 {} 件 | "
                        + "信封主密钥: {} | 密钥解析链: {} | 租户密钥 SPI: {} | FPC1 双读: legacy-透传 {} | "
                        + "脱敏策略 {} 类）",
                factory.defaultSymmetricAlgorithm(),
                factory.defaultAsymmetricAlgorithm(),
                factory.defaultHashAlgorithm(),
                registered,
                envelope.isReady() ? "已配置" : "未配置（租户密钥隔离不可用）",
                chainDescription,
                keyProviders.getIfAvailable() == null ? "OFF" : "ON",
                properties.isLegacyReadEnabled() ? "ON（迁移窗口）" : "OFF（fail-closed）",
                desensitizeFactory.registeredCount());
    }
}
