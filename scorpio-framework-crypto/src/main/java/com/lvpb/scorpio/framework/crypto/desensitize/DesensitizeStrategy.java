package com.lvpb.scorpio.framework.crypto.desensitize;

/**
 * 脱敏策略 SPI（23 号 Q8 裁决——"真正关键是 SPI"：业务注册光路编码/设备编号等自有类型）
 *
 * <p><b>注册制</b>：实现声明为 Spring Bean 即被工厂收集（内置八策略同机制注册
 * ——业务以同码 Bean 覆盖内置行为）。类型码即 {@link #type()} 返回值，唯一性
 * 由工厂启动期校验（重复即 S-Fail 拒启动）。</p>
 *
 * <p><b>纯函数契约</b>：每策略约十行纯函数——入参出参字符串，无状态无 IO；
 * 空白短路归工厂统一处理（策略收到的值已保证非空白）。</p>
 *
 * @author lvpb
 */
public interface DesensitizeStrategy {

    /**
     * 本策略处理的类型码（注解 {@code @Desensitize#type()} 引用——String 扩展位）。
     *
     * @return 类型码（非空唯一）
     */
    String type();

    /**
     * 脱敏处理（纯函数——入参由工厂保证非空白非 null：空白/enabled=false 在工厂层
     * 短路直通，策略不重复判空）。
     *
     * @param value 原始值（非空非空白）
     * @return 脱敏后的值
     */
    String desensitize(String value);
}
