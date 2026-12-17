package com.lvpb.scorpio.framework.mybatis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MyBatis 模块开关，前缀 {@code scorpio.mybatis}。只有 {@code enabled}。
 * 映射、连表判空和连接池仍用 MyBatis-Plus 与数据源自己的配置。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties("scorpio.mybatis")
public class ScorpioMybatisProperties {

    /**
     * 是否装配审计填充、逻辑删除补写和拦截器。默认 true；设为 false 时这些增强不注册。
     */
    private boolean enabled = true;
}
