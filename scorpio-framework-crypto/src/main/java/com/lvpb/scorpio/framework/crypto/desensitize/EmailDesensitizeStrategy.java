package com.lvpb.scorpio.framework.crypto.desensitize;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;


/**
 * 邮箱（首字符 + 域名：s******@ex.com）脱敏策略（23 号 Q8——内置八策略之一，注册制收集）。
 *
 * <p>长度不足护栏：显式原样返回（不依赖掩码工具的越界兜底——显式优于隐式）。
 * forge 同名策略存在域重复拼接缺陷（hide 原位替换不截断仍追加后缀），scorpio 已修正。</p>
 *
 * @author lvpb
 */
public class EmailDesensitizeStrategy implements DesensitizeStrategy {

    /**
     * 类型码（注解 @Desensitize#type() 引用）。
     * @return PHONE 系常量
     */
    @Override
    public String type() {
        return DesensitizeConstants.EMAIL;
    }

    /**
     * 掩码处理：首字符保留 + 域名透传（s******@ex.com）。
     * @param value 原始值（非空非空白）
     * @return 掩码后的值（无 @ 或 @ 位次不足原样返回）
     */
    @Override
    public String desensitize(String value) {
        int atIndex = value.indexOf('@');
        if (atIndex <= 1) {
            return value;
        }
        // 掩码 [1, atIndex)——hide 原位替换不截断，域名段已在结果内，不再拼接后缀
        return CryptoStrings.hide(value, 1, atIndex);
    }
}
