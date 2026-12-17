/**
 * 社交登录机制（外部 IdP 连接，非本系统 OAuth2 Server）。
 *
 * <pre>
 * spi/     SocialClient、SocialPlatformConfigSource、SocialAccountStore
 * model/   配置/档案/绑定用户/授权票据
 * client/  内置钉钉、码云
 * service/ SocialClientRegistry、SocialLoginService
 * </pre>
 *
 * <p>平台为有限枚举 {@link com.lvpb.scorpio.framework.social.constant.SocialPlatform}。
 * 纯 auth：{@code SocialLoginService#loginByCode} → {@code AuthSession}；
 * 引入 oauth：{@code grant_type=social} 优先 {@code requireBound}。</p>
 * @author lvpb
 * @since 2026-12-10
 */
package com.lvpb.scorpio.framework.social;
