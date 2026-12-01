package com.lvpb.scorpio.framework.crypto.desensitize;

import org.jspecify.annotations.Nullable;

/**
 * 脱敏编程式门面（Q8-Ext 2026-11-02 用户裁决——低代码配置驱动的动态脱敏入口）
 *
 * <p><b>双通道分工</b>：</p>
 * <ul>
 *   <li><b>注解静态通道</b>（{@code @Desensitize}）：写码时定死——手写 VO 场景，
 *   开发者直接用；</li>
 *   <li><b>本门面编程式通道</b>：低代码平台按组件配置（设计器面板"是否脱敏 +
 *   脱敏方式"）在数据出口动态调用——配置存类型码与参数，运行时直传。</li>
 * </ul>
 *
 * <p>两通道经 {@link DesensitizeOption} 归一走同一掩码路径（工厂核心方法），
 * 语义零分叉：内置具名类型（PHONE 等八种）+ 参数化双类型（CUSTOM 保留规则 /
 * HIDE_SUFFIX 隐藏后 N 位）+ 业务 SPI 自定义类型全部同规可用。</p>
 *
 * <p><b>低代码接入姿势</b>（电话号码组件示例）：面板开关映射 enabled、方式下拉
 * 映射类型码（常规=PHONE / 隐藏后4位=hideSuffix(4) / 隐藏后8位=hideSuffix(8)），
 * 数据出口按字段配置取本门面处理；空白值与 enabled=false 原样直通（框架侧最后
 * 一道兜底，组件开关语义归平台配置层）。</p>
 *
 * <p>线程安全：工厂委托无状态可并发调用。</p>
 *
 * @author lvpb
 */
public class DesensitizeService {

    /**
     * 策略工厂（注册索引 + 参数化兜底）
     */
    private final DesensitizeStrategyFactory factory;

    /**
     * 构造注入。
     *
     * @param factory 策略工厂（注册制索引 + 参数化兜底）
     */
    public DesensitizeService(DesensitizeStrategyFactory factory) {
        this.factory = factory;
    }

    /**
     * 按类型码脱敏（面板下拉直存类型码场景——参数全默认走具名/注册策略）。
     *
     * @param type  类型码（DesensitizeConstants 内置十种或业务自定义常量）
     * @param value 原始值
     * @return 脱敏后的值（空白原样）
     */
    public String desensitize(String type, @Nullable String value) {
        return desensitize(DesensitizeOption.of(type), value);
    }

    /**
     * 按参数集脱敏（低代码配置直传——类型 + 参数一次给全）。
     *
     * @param option 脱敏参数集（enabled=false/空白原样直通）
     * @param value  原始值
     * @return 脱敏后的值
     */
    public String desensitize(DesensitizeOption option, @Nullable String value) {
        return factory.desensitize(option, value);
    }
}
