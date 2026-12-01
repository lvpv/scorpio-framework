package com.lvpb.scorpio.framework.mybatis.config;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.lvpb.scorpio.framework.core.contract.TextEncryptor;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.mybatis.exception.MybatisReason;
import com.lvpb.scorpio.framework.mybatis.handler.AuditMetaObjectHandler;
import com.lvpb.scorpio.framework.mybatis.interceptor.CountOnePaginationInnerInterceptor;
import com.lvpb.scorpio.framework.mybatis.interceptor.EncryptedFieldRegistry;
import com.lvpb.scorpio.framework.mybatis.interceptor.FieldCryptoInterceptor;
import com.lvpb.scorpio.framework.mybatis.interceptor.LogicDeleteAuditInnerInterceptor;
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
import org.springframework.context.annotation.Import;

/**
 * mybatis 模块自动装配（14 号规格，能力模块标准形态）
 *
 * <p><b>装配内容：</b></p>
 * <ul>
 *   <li>{@link AuditMetaObjectHandler}——审计填充（业务自定义 MetaObjectHandler 时让位，
 *       正确扩展姿势=继承重写，见其 Javadoc）；</li>
 *   <li>{@link MybatisPlusInterceptor}——拦截器编排序（本类自行装配而非依赖 MP 原生
 *       自动收集——<b>顺序是设计契约</b>，自动收集的 Bean 顺序不可控）；</li>
 *   <li>数据源 fail-fast——引入且 enabled 但容器无 DataSource 时启动期报错
 *       （弃选 MP 原生静默跳过：基座埋雷不可接受）。</li>
 * </ul>
 *
 * <p><b>拦截器编排序（Q-M07 裁决，顺序即契约）：</b></p>
 * <ol>
 *   <li>租户行改写（F3 预留位——行级改写必须先于分页，否则 count 的是全租户数）</li>
 *   <li>数据权限改写（F4 预留位，同理）</li>
 *   <li>分页 CountOne（兼容性补丁）</li>
 *   <li>墓碑审计补写（逻辑删除 UPDATE 的 SET 补写）</li>
 *   <li>乐观锁（@Version 字段显式生效）</li>
 * </ol>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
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
     * 审计填充器（让位策略：业务自定义 MetaObjectHandler 时静默退位，Q-M05）。
     *
     * @return 审计填充器
     */
    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
    public AuditMetaObjectHandler scorpioAuditMetaObjectHandler() {
        return new AuditMetaObjectHandler();
    }

    /**
     * 拦截器编排（顺序即契约，见类 Javadoc；业务完全接管时让位——但须自行保证
     * "行级改写先于分页"的顺序，建议做法是继承本方法调 super 风格重排而非从零装配）。
     *
     * @return 拦截器编排器
     */
    @Bean
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor scorpioMybatisPlusInterceptor(
            org.springframework.beans.factory.ObjectProvider<com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor> tenantInterceptorProvider,
            org.springframework.beans.factory.ObjectProvider<com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor> dataPermissionInterceptorProvider) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // ① 租户行级改写（F3-tenant 收集模式：Bean 在场即插入，行级先于分页——16 号 Q-T04④；
        //    ObjectProvider 安全收集——仅引 mybatis 无 tenant 时零干预）
        tenantInterceptorProvider.ifAvailable(interceptor::addInnerInterceptor);
        // ② F4-dataPermission 收集位（19 号 Q7 裁决序：tenant → datapermission → 分页；
        //    仅引 mybatis 无 datapermission 时零干预——预留位兑现：AND 追加逻辑等价、
        //    无 tenant 部署链自动变短且 datapermission 独立运转）
        dataPermissionInterceptorProvider.ifAvailable(interceptor::addInnerInterceptor);
        interceptor.addInnerInterceptor(new CountOnePaginationInnerInterceptor());
        interceptor.addInnerInterceptor(new LogicDeleteAuditInnerInterceptor());
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }

    // ==================== 字段加密（23 号 Q3 裁决 A——依赖仅指 core，与 crypto 互不相识） ====================

    /**
     * 加密字段注册表（拦截缓存 + 迁移枚举源——启动期 seed 后全量可见）。
     *
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public EncryptedFieldRegistry encryptedFieldRegistry() {
        return new EncryptedFieldRegistry();
    }

    /**
     * 字段加密拦截器（ParameterHandler 写加密 + ResultSetHandler 读解密）。
     * <b>在此处解析 Provider 而非 @ConditionalOnBean</b>——Bean 方法体求值时全部
     * Bean 定义已注册，免自动装配顺序陷阱；无实现时 encryptor=null 透传零干预
     * （有字段无实现的组合由启动断言 S-Fail 拒绝）。
     *
     * @param registry          注册表
     * @param encryptorProvider 加密器 Provider（多个实现时 getIfAvailable 启动即炸——确定性红线）
     * @return 拦截器
     */
    @Bean
    @ConditionalOnMissingBean
    public FieldCryptoInterceptor fieldCryptoInterceptor(EncryptedFieldRegistry registry,
            org.springframework.beans.factory.ObjectProvider<TextEncryptor> encryptorProvider) {
        return new FieldCryptoInterceptor(registry, encryptorProvider.getIfAvailable());
    }

    /**
     * 单例就绪后、流量前：数据源 fail-fast + 字段加密 seed/S-Fail 断言 + 启动自知日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (applicationContext.getBeanNamesForType(DataSource.class).length == 0) {
            throw new FrameworkException(MybatisReason.DATASOURCE_MISSING);
        }
        String cryptoSummary = seedAndAssertFieldCrypto();
        log.info("[scorpio] mybatis {} 已装配（实体基类三层 | 审计填充 | 墓碑 delFlag+补写 | 分页桥接 | 拦截器编排 | 字段加密 {}）",
                VersionUtils.resolveRevision(ScorpioMybatisAutoConfiguration.class),
                cryptoSummary);
    }

    /**
     * 字段加密 seed + S-Fail 断言：注册表从 MyBatis Configuration 预热全量实体后，
     * "有加密字段但无 core.TextEncryptor 实现"即拒启动（防注解在而加密不在的
     * 静默裸奔——23 号 Q3 红线）。
     *
     * @return 自知日志描述（无字段/在场列数状态）
     */
    private String seedAndAssertFieldCrypto() {
        EncryptedFieldRegistry registry = applicationContext.getBean(EncryptedFieldRegistry.class);
        org.apache.ibatis.session.SqlSessionFactory sessionFactory = applicationContext
                .getBeanProvider(org.apache.ibatis.session.SqlSessionFactory.class)
                .getIfAvailable();
        if (ObjectUtil.isNotNull(sessionFactory)) {
            registry.seedFrom(sessionFactory.getConfiguration());
        }
        TextEncryptor encryptor = applicationContext.getBeanProvider(TextEncryptor.class).getIfAvailable();
        if (registry.hasAnyEncryptedFields() && ObjectUtil.isNull(encryptor)) {
            throw new FrameworkException(MybatisReason.ENCRYPTOR_REQUIRED);
        }
        int columns = registry.allEncryptedFields().size();
        return columns == 0 ? "OFF（无 @EncryptedField 声明）" : "ON（" + columns + " 列）";
    }
}
