package com.lvpb.scorpio.framework.cache.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * cache 模块配置面（24 号规格——Q2 拓扑驱动 + Q8 配置极简）
 *
 * <p>配置极简是刻意的（forge 同判）：全部策略在注解里显式声明（显式优于隐式），
 * 配置面只管实例级开关与应用编码；Redis 拓扑由 spring.data.redis 标准段驱动
 * （redisson starter 原生三模式自适应），本模块只做启动期自知暴露。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.cache")
public class ScorpioCacheProperties {

    /**
     * 模块总开关（false=装配类整体不生效）
     */
    private boolean enabled = true;

    /**
     * 应用编码（物理 key 第二段——多应用共用 Redis 的隔离；空则装配期回填
     * spring.application.name，两者皆缺省 "scorpio"）
     */
    private String applicationCode;
}
