package com.lvpb.scorpio.framework.mybatis.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.lvpb.scorpio.framework.core.contract.TextEncryptor;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mybatis.exception.MybatisReason;
import com.lvpb.scorpio.framework.mybatis.handler.AuditMetaObjectHandler;
import com.lvpb.scorpio.framework.mybatis.interceptor.CountOnePaginationInnerInterceptor;
import com.lvpb.scorpio.framework.mybatis.interceptor.EncryptedFieldRegistry;
import com.lvpb.scorpio.framework.mybatis.interceptor.FieldCryptoInterceptor;
import com.lvpb.scorpio.framework.mybatis.interceptor.LogicDeleteAuditInnerInterceptor;
import java.util.Objects;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * MyBatis-Plus 审计填充与拦截器装配。
 *
 * <p>拦截器顺序：租户行、数据权限、分页、逻辑删除审计、乐观锁。对应 Bean 不存在则跳过。
 * 业务若自行提供 {@code MybatisPlusInterceptor}，须保证行级改写在分页之前。
 * 声明了 {@code @EncryptedField} 但没有 {@link TextEncryptor} 时拒绝启动。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.mybatis", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioMybatisProperties.class)
public class ScorpioMybatisAutoConfiguration implements SmartInitializingSingleton {

    /**
     * 应用上下文（数据源 fail-fast 检测用）
     */
    private final ApplicationContext applicationContext;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文（非 null）
     */
    public ScorpioMybatisAutoConfiguration(@NonNull ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 审计填充器。业务自己提供 MetaObjectHandler 时本实现让位。
     *
     * @return 审计填充器
     */
    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
    public AuditMetaObjectHandler scorpioAuditMetaObjectHandler() {
        return new AuditMetaObjectHandler();
    }

    /**
     * 组装拦截器。业务已有 {@code MybatisPlusInterceptor} 时不注册。顺序见类说明。
     *
     * @return 拦截器编排器
     */
    @Bean
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor scorpioMybatisPlusInterceptor(
            org.springframework.beans.factory.ObjectProvider<com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor> tenantInterceptorProvider,
            org.springframework.beans.factory.ObjectProvider<com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor> dataPermissionInterceptorProvider) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 租户、数据权限的 Bean 不存在则跳过，且必须排在分页之前。
        tenantInterceptorProvider.ifAvailable(interceptor::addInnerInterceptor);
        dataPermissionInterceptorProvider.ifAvailable(interceptor::addInnerInterceptor);
        interceptor.addInnerInterceptor(new CountOnePaginationInnerInterceptor());
        interceptor.addInnerInterceptor(new LogicDeleteAuditInnerInterceptor());
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }

    /**
     * 加密字段注册表。启动预热后可枚举已声明的加密列。
     *
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public EncryptedFieldRegistry encryptedFieldRegistry() {
        return new EncryptedFieldRegistry();
    }

    /**
     * 字段加密拦截器：写入加密，读出解密。在方法体内取 {@link TextEncryptor}，避免装配顺序导致漏检。
     * 没有实现时原样放行；已声明加密字段却没有实现时，启动阶段拒绝。
     *
     * @param registry          注册表
     * @param encryptorProvider 加密器；多个实现时启动失败
     * @return 拦截器
     */
    @Bean
    @ConditionalOnMissingBean
    public FieldCryptoInterceptor fieldCryptoInterceptor(EncryptedFieldRegistry registry,
            org.springframework.beans.factory.ObjectProvider<TextEncryptor> encryptorProvider) {
        return new FieldCryptoInterceptor(registry, encryptorProvider.getIfAvailable());
    }

    /**
     * 单例就绪后检查数据源，并预热加密字段。没有数据源，或有加密字段却没有加密器时，拒绝启动。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (applicationContext.getBeanNamesForType(DataSource.class).length == 0) {
            throw new FrameworkException(MybatisReason.DATASOURCE_MISSING);
        }
        String cryptoSummary = seedAndAssertFieldCrypto();
        log.info("[scorpio] mybatis 已装配（实体基类三层 | 审计填充 | 墓碑 delFlag+补写 | 分页桥接 | 拦截器编排 | 字段加密 {}）",
                cryptoSummary);
    }

    /**
     * 预热加密字段。有加密字段但没有 {@link TextEncryptor} 时拒绝启动。
     *
     * @return 启动日志中的加密状态描述
     */
    private String seedAndAssertFieldCrypto() {
        EncryptedFieldRegistry registry = applicationContext.getBean(EncryptedFieldRegistry.class);
        org.apache.ibatis.session.SqlSessionFactory sessionFactory = applicationContext
                .getBeanProvider(org.apache.ibatis.session.SqlSessionFactory.class)
                .getIfAvailable();
        if (Objects.nonNull(sessionFactory)) {
            registry.seedFrom(sessionFactory.getConfiguration());
        }
        TextEncryptor encryptor = applicationContext.getBeanProvider(TextEncryptor.class).getIfAvailable();
        if (registry.hasAnyEncryptedFields() && Objects.isNull(encryptor)) {
            throw new FrameworkException(MybatisReason.ENCRYPTOR_REQUIRED);
        }
        int columns = registry.allEncryptedFields().size();
        return columns == 0 ? "OFF（无 @EncryptedField 声明）" : "ON（" + columns + " 列）";
    }
}
