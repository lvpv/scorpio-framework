package com.lvpb.scorpio.framework.sso.spi;

import java.util.List;

/**
 * SSO 接入方配置（21 号规格——SsoClientProvider SPI 的数据面）
 *
 * <p>字段面精确对齐官方 {@code cn.dev33.satoken.sso.config.SaSsoClientModel}
 * （1.46 字节码实证：client/allowUrl/isPush/isSlo/secretKey/serverUrl/pushUrl）。
 * scorpio record 不外泄组件模型——转译发生在 {@code SsoClientDataBridge} 桥内。</p>
 *
 * <p><b>安全红线</b>（官方 check-domain 强提示）：allowUrlList 必须实配精确域名，
 * 禁止通配 {@code *}——redirect 校验（{@code checkRedirectUrl}）依赖此白名单
 * 防止 ticket 劫持。</p>
 *
 * @param client       接入方标识（唯一键）
 * @param allowUrlList redirect 白名单（桥内 join 为官方逗号分隔 allowUrl）
 * @param secretKey    通讯秘钥（模式三 HTTP 验签 + 推送签名）
 * @param isPush       是否接收 Server 推送消息（登录/注销/业务通知）
 * @param isSlo        是否参加单点注销
 * @param serverUrl    接入方根地址（Server 推送时拼 pushUrl 用——0.0.0.0 不能被推送）
 * @param pushUrl      接收推送地址（空则默认 {serverUrl}/sso/pushC——官方 splicingPushUrl）
 * @author lvpb
 */
public record SsoClientConfig(
        String client,
        List<String> allowUrlList,
        String secretKey,
        Boolean isPush,
        Boolean isSlo,
        String serverUrl,
        String pushUrl) {
}
