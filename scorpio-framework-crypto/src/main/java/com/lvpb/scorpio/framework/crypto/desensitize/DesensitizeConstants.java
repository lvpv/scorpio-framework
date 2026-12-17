package com.lvpb.scorpio.framework.crypto.desensitize;

/**
 * 脱敏类型常量（内置 9 种 + SPI 扩展位）
 *
 * <p><b>String + 常量约定而非枚举</b>（4.1 纪律：策略注册表扩展点用常量不用
 * 枚举——枚举封死业务扩展）：业务自定义类型（光路编码/设备编号等）定义己方
 * 常量字符串 + 实现 {@link DesensitizeStrategy} 注册 Bean 即成新类型，
 * 注解侧 {@code @Desensitize(type = "FIBER_CODE")} 直接引用。</p>
 *
 * <p>{@link #CUSTOM} 特殊：默认参数化掩码（注解 prefixKeep/suffixKeep/replaceChar
 * 定制保留规则），注册同码策略 Bean 则覆盖该行为。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class DesensitizeConstants {

    /**
     * 自定义脱敏（参数化掩码——注解携带保留规则）
     */
    public static final String CUSTOM = "CUSTOM";

    /**
     * 手机号（前 3 后 4：138****8000）
     */
    public static final String PHONE = "PHONE";

    /**
     * 身份证号（前 6 后 4：110101********1234）
     */
    public static final String ID_CARD = "ID_CARD";

    /**
     * 邮箱（首字符 + 域名：a****@ex.com）
     */
    public static final String EMAIL = "EMAIL";

    /**
     * 银行卡号（前 6 后 4：622202******1234）
     */
    public static final String BANK_CARD = "BANK_CARD";

    /**
     * 姓名（留姓：张**）
     */
    public static final String NAME = "NAME";

    /**
     * 地址（留前 6：新疆乌鲁木齐市***）
     */
    public static final String ADDRESS = "ADDRESS";

    /**
     * 密码（全掩码：******）
     */
    public static final String PASSWORD = "PASSWORD";

    /**
     * 车牌号（前 2 后 2：新A**56）
     */
    public static final String CAR_LICENSE = "CAR_LICENSE";

    /**
     * 隐藏后 N 位（从尾部起算——变长安全；N 经注解 hideLast / 门面 Option 传入；
     * 注册同码策略 Bean 可覆盖参数化兜底）——2026-11-02 低代码双通道扩展
     */
    public static final String HIDE_SUFFIX = "HIDE_SUFFIX";

    /**
     * 私有构造（常量类）。
     */
    private DesensitizeConstants() {
    }
}