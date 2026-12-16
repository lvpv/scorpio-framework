package com.lvpb.scorpio.framework.crypto.desensitize;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;


/**
 * 密码（全掩码：******）脱敏策略（23 号 Q8——内置八策略之一，注册制收集，算法对齐 forge 生产语义）。
 *
 * <p>长度不足护栏：显式原样返回（不依赖掩码工具的越界兜底——显式优于隐式）。</p>
 *
 * @author lvpb
 */
public class PasswordDesensitizeStrategy implements DesensitizeStrategy {

    /**
     * 类型码（注解 @Desensitize#type() 引用）。
     * @return PHONE 系常量
     */
    @Override
    public String type() {
        return DesensitizeConstants.PASSWORD;
    }

    /**
     * 掩码处理：全掩码（******）。
     * @param value 原始值（非空非空白）
     * @return 掩码后的值（无护栏——密码恒全掩）
     */
    @Override
    public String desensitize(String value) {

        return CryptoStrings.repeat('*', value.length());
    }
}
