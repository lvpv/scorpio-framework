package com.lvpb.scorpio.framework.crypto.desensitize;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;


/**
 * 银行卡号（前 6 后 4：622202******1234）脱敏策略（23 号 Q8——内置八策略之一，注册制收集，算法对齐 forge 生产语义）。
 *
 * <p>长度不足护栏：显式原样返回（不依赖掩码工具的越界兜底——显式优于隐式）。</p>
 *
 * @author lvpb
 */
public class BankCardDesensitizeStrategy implements DesensitizeStrategy {

    /**
     * 类型码（注解 @Desensitize#type() 引用）。
     * @return PHONE 系常量
     */
    @Override
    public String type() {
        return DesensitizeConstants.BANK_CARD;
    }

    /**
     * 掩码处理：前 6 后 4（622202******1234）。
     * @param value 原始值（非空非空白）
     * @return 掩码后的值（长度不足 10 位原样返回）
     */
    @Override
    public String desensitize(String value) {
        if (value.length() < 10) {
            return value;
        }
        return CryptoStrings.hide(value, 6, value.length() - 4);
    }
}
