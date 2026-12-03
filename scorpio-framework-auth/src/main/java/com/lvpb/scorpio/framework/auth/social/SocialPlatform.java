package com.lvpb.scorpio.framework.auth.social;

/**
 * 社交平台标识（17 号规格 social——绑定表 platform 字段词汇）
 *
 * @author lvpb
 */
public enum SocialPlatform {
    /** 钉钉（企业内部应用/扫码） */
    DINGTALK,
    /** 企业微信 */
    WECHAT,
    /** 飞书 */
    FEISHU,
    /** Gitee */
    GITEE,
    /** 微信（个人/小程序——差异大，Profile 由业务补充 17 号裁决） */
    WECHAT_OPEN,
    /** 本地 Mock IdP（example / H5 联调，不依赖外网密钥） */
    MOCK
}
