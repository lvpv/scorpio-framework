/**
 * Scorpio OAuth：客户端登记走业务 {@code SaOAuth2DataLoader}（通常库表）。
 *
 * <pre>
 * constant/  OauthConstants、OauthGrantTypes、OauthExceptionCode
 * grant/     各 GrantTypeHandler（password / sms / qr / social / refresh / device）
 * session/   OauthSessionService、OauthRefreshContext、OauthTokenExtra（Sa≡AT、extra 类型约定）
 * endpoint/  开放 /oauth2/*；OIDC discovery/JWKS；introspect；getRedirectUri
 * oidc/      RSA id_token、JWKS、Discovery
 * pkce/      授权码 PKCE（S256/plain）
 * strategy/  AT↔Sa 会话互通
 * client/    登记簿寿命 / 并发策略
 * spi/       验身、userinfo
 * </pre>
 *
 * <p>管理端与第三方共用一套票：登录只走 {@code /oauth2/token}。</p>
 * @author lvpb
 * @since 2026-12-09
 */
package com.lvpb.scorpio.framework.oauth;
