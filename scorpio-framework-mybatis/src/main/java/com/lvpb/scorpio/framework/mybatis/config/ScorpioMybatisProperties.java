package com.lvpb.scorpio.framework.mybatis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * mybatis 模块配置面（14 号规格 Q-M03）
 *
 * <p><b>配置面最小化</b>：本模块自有配置仅 enabled 一项——其余全部走原生前缀：
 * {@code mybatis-plus.*}（mapper-locations/global-config 等，原生默认已是好约定）、
 * {@code mybatis-plus-join.if-exists}（MPJ 判空策略）、
 * {@code spring.datasource.druid.*}（连接池细调）——三方配置零透传（转发无联动
 * 语义即无增值）。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.mybatis")
public class ScorpioMybatisProperties {

    /**
     * 增强层开关（Q-M01 X 裁决）：默认 true——引入即生效、零配置；
     * 显式置 false 时 scorpio 增强（实体基类填充/墓碑补写/分页桥接/拦截器编排）
     * 退场，回退 MP 原生行为——这是被传递引入时的唯一退出通道。
     */
    private boolean enabled = true;
}
