package com.lvpb.scorpio.framework.auth.config;

import com.lvpb.scorpio.framework.auth.filter.ExecuteIdentityFilter;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

/**
 * sa-token 默认 token 头名治理（17 号规格补全，2026-10-31 实测回填）
 *
 * <p><b>缺陷背景：</b>sa-token 默认从 "satoken" 请求头读 token——与 scorpio
 * 的 {@code scorpio-token}（12 号命名基线）不一致：StpUtil.isLogin() 恒 false
 * （ExecuteIdentityFilter 不写身份）+ 注解校验 NotLoginException。
 * 曾尝试注册 SaTokenConfig Bean——与 starter 的 SaBeanRegister.getSaTokenConfig
 * 无条件 Bean 双定义冲突（"expected single matching bean but found 2"）。</p>
 *
 * <p><b>方案：</b>sa-token starter 的 SaTokenConfigFactory 从 Spring Environment
 * 读取 {@code sa-token.*} 属性——本处理器注入<b>最低优先级默认值</b>
 * （sa-token.token-name=scorpio-token）：业务 yml 显式配置即覆盖（治理不越权），
 * 不配置则框架基线生效。</p>
 *
 * @author lvpb
 */
public class SaTokenEnvironmentPostProcessor implements EnvironmentPostProcessor {

    /**
     * 默认属性源名（排障定位锚点）
     */
    private static final String PROPERTY_SOURCE_NAME = "scorpioAuthDefaults";

    /**
     * sa-token 配置前缀（starter SaTokenConfigFactory 契约）
     */
    private static final String SA_TOKEN_PREFIX = "sa-token.";

    @Override
    public void postProcessEnvironment(@NonNull ConfigurableEnvironment environment,
            @NonNull SpringApplication application) {
        MutablePropertySources sources = environment.getPropertySources();
        if (sources.contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        Map<String, Object> defaults = new HashMap<>();
        // token 请求头名对齐 scorpio-token（业务显式配置 sa-token.token-name 时被覆盖）
        defaults.put(SA_TOKEN_PREFIX + "token-name", ExecuteIdentityFilter.TOKEN_HEADER);
        // 多端会话语义（2026-10-31 example-auth 实测回填）：sa-token 默认 is-concurrent=true
        // （同设备新旧 token 并存——挤下线语义失效）；scorpio 基线 = 同设备互斥挤下线、
        // 异设备共存（ClientType 设备维度会话域）。业务 yml 显式配置可覆盖
        defaults.put(SA_TOKEN_PREFIX + "is-concurrent", "false");
        // 动态 active-timeout 开关（v1.3 P0 实测回填）：sa-token 默认 false 时
        // SaLoginParameter.setActiveTimeout 的 per-token 覆盖不生效（config 全景页实证）——
        // scorpio 超时矩阵依赖设备档 active 覆盖，必须启用
        defaults.put(SA_TOKEN_PREFIX + "dynamic-active-timeout", "true");
        // 最低优先级：addLast——业务 yml/命令行/系统属性全部优先生效，仅补默认不越权
        //（不锚定 commandLineArgs——PropertySource 未建时 addAfter 抛
        // IllegalArgumentException，实测踩坑；addLast 语义即兜底）
        sources.addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
    }
}
