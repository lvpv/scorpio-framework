package com.lvpb.scorpio.framework.sso.spi;

import java.util.List;

/**
 * SSO 接入方配置，是 {@link SsoClientProvider} 的数据。
 *
 * <p>字段对应 Sa-Token {@code SaSsoClientModel}：client、allowUrl、isPush、isSlo、secretKey、serverUrl、pushUrl。
 * 转成官方模型发生在 {@code SsoClientDataBridge}。</p>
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
 * @since 2026-12-02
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
