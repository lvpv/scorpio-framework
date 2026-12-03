package com.lvpb.scorpio.framework.log.constant;

/**
 * log 模块常量（39 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class LogConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.log";

    /**
     * 审计上下文的 request attribute 键（请求级作用域——36 号卡 5.9）
     */
    public static final String AUDIT_CONTEXT_ATTRIBUTE = "scorpio.log.auditContext";

    /**
     * Header 无条件黑名单（CONVENTIONS §7 红线——永不记录，注解显式声明也不可越过）
     */
    public static final String[] FORBIDDEN_HEADERS = {"Authorization", "Cookie", "Set-Cookie"};

    /**
     * 字段名黑名单（层 1 规则——值替换 MASK_TEXT，不记原长防长度侧信道）
     */
    public static final String[] SENSITIVE_FIELDS = {
            "password", "passwd", "pwd", "token", "accessToken", "refreshToken",
            "authorization", "cookie", "secret", "apiKey", "privateKey",
            "idCard", "bankCard"
    };

    /**
     * 按字段名部分脱敏（层 1.5——Map 键 / 未标 @LogMask 的同名字段；
     * 键一律小写比对）。值列为 crypto {@code DesensitizeConstants} 类型码。
     */
    public static final String[][] PARTIAL_MASK_FIELDS = {
            {"mobile", "PHONE"},
            {"phone", "PHONE"},
            {"telephone", "PHONE"},
            {"tel", "PHONE"},
            {"cellphone", "PHONE"},
            {"mobilephone", "PHONE"},
            {"email", "EMAIL"},
            {"mail", "EMAIL"},
            {"idcard", "ID_CARD"},
            {"bankcard", "BANK_CARD"},
            {"realname", "NAME"},
            {"fullname", "NAME"}
    };

    /**
     * 脱敏替换文本（统一定长——不泄漏原值长度）
     */
    public static final String MASK_TEXT = "***";

    /**
     * 截断标记后缀（超 max-text-length 时附加）
     */
    public static final String TRUNCATED_SUFFIX = "...[truncated]";

    /**
     * 日志事件的 mq eventType 前缀（RELIABLE 投递的事件路由键）
     */
    public static final String EVENT_TYPE_PREFIX = "scorpio.log.";

    private LogConstants() {
    }
}
