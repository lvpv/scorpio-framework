package com.lvpb.scorpio.framework.crypto.desensitize;

/**
 * 脱敏参数载体（双通道归一——Q8-Ext 2026-11-02 用户裁决）
 *
 * <p><b>双通道</b>：注解（静态，写码定死）与 {@link DesensitizeService}（编程式，
 * 低代码配置驱动）两入口统一收敛为本参数集——单一掩码路径，语义无分叉。</p>
 *
 * <p><b>参数生效规则</b>：</p>
 * <ul>
 *   <li>type 命中注册策略（内置八具名或业务自定义）→ 只走策略，参数集不参与</li>
 *   <li>type=CUSTOM 无同码策略 → prefixKeep/suffixKeep/replaceChar 参数化掩码</li>
 *   <li>type=HIDE_SUFFIX 无同码策略 → hideLast/replaceChar 从尾部起算掩码</li>
 *   <li>enabled=false 或空白值 → 原样返回（最后一道兜底开关）</li>
 * </ul>
 *
 * @param type        类型码（非空——DesensitizeConstants 内置十种或业务自定义常量）
 * @param prefixKeep  前置保留长度（CUSTOM 参数化语义）
 * @param suffixKeep  后置保留长度（同上）
 * @param hideLast    隐藏后 N 位（HIDE_SUFFIX 参数化语义；N>=值长全掩、N<=0 拒绝）
 * @param replaceChar 掩码替换字符
 * @param enabled     是否启用（false=原样返回）
 * @author lvpb
 */
public record DesensitizeOption(
        String type,
        int prefixKeep,
        int suffixKeep,
        int hideLast,
        char replaceChar,
        boolean enabled) {

    /**
     * 默认掩码字符。
     */
    private static final char DEFAULT_REPLACE_CHAR = '*';

    /**
     * 类型码直取（面板下拉存类型码的场景——参数全默认）。
     *
     * @param type 类型码
     * @return 参数集
     */
    public static DesensitizeOption of(String type) {
        return new DesensitizeOption(type, 0, 0, 0, DEFAULT_REPLACE_CHAR, true);
    }

    /**
     * 隐藏后 N 位（低代码"隐藏后4位/后8位"配置直传）。
     *
     * @param hideLast 隐藏位数（正数）
     * @return 参数集
     */
    public static DesensitizeOption hideSuffix(int hideLast) {
        return new DesensitizeOption(DesensitizeConstants.HIDE_SUFFIX, 0, 0, hideLast,
                DEFAULT_REPLACE_CHAR, true);
    }

    /**
     * 自定义保留规则（前 X 后 Y）。
     *
     * @param prefixKeep 前置保留长度
     * @param suffixKeep 后置保留长度
     * @return 参数集
     */
    public static DesensitizeOption custom(int prefixKeep, int suffixKeep) {
        return new DesensitizeOption(DesensitizeConstants.CUSTOM, prefixKeep, suffixKeep, 0,
                DEFAULT_REPLACE_CHAR, true);
    }

    /**
     * 注解 → 参数集适配（静态通道进归一核心）。
     *
     * @param annotation 脱敏注解
     * @return 参数集
     */
    public static DesensitizeOption from(Desensitize annotation) {
        return new DesensitizeOption(annotation.type(), annotation.prefixKeep(),
                annotation.suffixKeep(), annotation.hideLast(), annotation.replaceChar(),
                annotation.enabled());
    }
}
