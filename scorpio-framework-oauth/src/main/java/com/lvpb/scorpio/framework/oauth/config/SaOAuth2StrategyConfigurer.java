package com.lvpb.scorpio.framework.oauth.config;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.facade.LoginResult;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * sa-token OAuth2 Strategy 回调配置器（18 号 v1.1 P0-2——授权码模式可运行前提）
 *
 * <p>含官方「OAuth2 与登录会话数据互通」：{@code createAccessToken} 返回会话令牌；
 * 授权码/隐藏式浏览器流提供 HTML 登录页与确认页（对齐官方 oauth2-server demo）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SaOAuth2StrategyConfigurer {

    /**
     * @param authFacadeProvider     门面 Provider
     * @param clientProviderProvider 客户端 SPI（可空——无则会话互斥走全局）
     */
    public SaOAuth2StrategyConfigurer(
            @NonNull ObjectProvider<AuthFacade> authFacadeProvider,
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        AuthFacade authFacade = authFacadeProvider.getIfAvailable();
        AuthClientProvider clientProvider = clientProviderProvider.getIfAvailable();

        // 官方：https://sa-token.com/oauth2/oauth2-interworking.html
        SaOAuth2Strategy.instance.createAccessToken = (clientId, loginId, scopes) -> {
            Object current = StpUtil.getLoginIdDefaultNull();
            if (ObjectUtil.isNotNull(current)
                    && StrUtil.equals(String.valueOf(current), String.valueOf(loginId))) {
                return Optional.ofNullable(StpUtil.getTokenValue())
                        .filter(StrUtil::isNotBlank)
                        .orElseGet(() -> StpUtil.getOrCreateLoginSession(loginId));
            }
            return StpUtil.getOrCreateLoginSession(loginId);
        };

        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) -> {
            if (ObjectUtil.isNull(authFacade)) {
                return SaResult.error("未集成 auth 登录引擎——业务请覆写 SaOAuth2Strategy.instance.doLoginHandle");
            }
            try {
                String ip = StrUtil.emptyIfNull(StrUtil.blankToDefault(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("X-Forwarded-For"),
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("RemoteAddr")));
                String userAgent = StrUtil.emptyIfNull(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("User-Agent"));
                String clientId = cn.dev33.satoken.context.SaHolder.getRequest().getParam("client_id");
                ClientConfig client = findClient(clientProvider, clientId);
                LoginResult result = authFacade.login(new LoginCommand(
                        AuthConstants.GRANT_TYPE_PASSWORD, name, pwd, null, null, null, null,
                        null, ClientType.ADMIN_WEB, ip, userAgent, null,
                        Optional.ofNullable(client).map(ClientConfig::concurrent).orElse(null),
                        Optional.ofNullable(client).map(ClientConfig::share).orElse(null),
                        Optional.ofNullable(client).map(ClientConfig::maxLoginCount).orElse(null)));
                // 基线 isReadCookie=false 不会落 Cookie；授权码浏览器流依赖 Cookie + Filter 提升为 Bearer 头
                writeBrowserSessionCookie();
                log.info("[scorpio] oauth doLoginHandle 登录成功: userId={}, clientId={}",
                        result.userId(), clientId);
                return SaResult.ok("登录成功");
            } catch (Exception ex) {
                log.warn("[scorpio] oauth doLoginHandle 登录失败: {}", ex.getMessage());
                return SaResult.error(ex.getMessage());
            }
        };

        // 授权码/隐藏式：未登录时返回 HTML（官方 login.html 姿势），AJAX /oauth2/doLogin 后 reload
        SaOAuth2Strategy.instance.notLoginView = SaOAuth2StrategyConfigurer::loginPageHtml;

        // 需用户确认授权时返回 HTML（官方 confirm.html 姿势）
        SaOAuth2Strategy.instance.confirmView = SaOAuth2StrategyConfigurer::confirmPageHtml;
    }

    /**
     * OAuth 认证中心登录页（纯 HTML，无外链依赖）。
     *
     * @return HTML
     */
    private static String loginPageHtml() {
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="utf-8"/>
                  <title>Scorpio OAuth2 · 登录</title>
                  <style>
                    body{font-family:system-ui,sans-serif;background:#f4f7f5;margin:0}
                    .box{max-width:420px;margin:18vh auto;padding:28px 32px;background:#fff;border-radius:12px;
                         box-shadow:0 8px 28px rgba(15,40,30,.08)}
                    h1{font-size:20px;margin:0 0 8px}
                    p{color:#667;margin:0 0 18px;font-size:13px}
                    label{display:block;font-size:13px;margin:10px 0 4px}
                    input{width:100%;box-sizing:border-box;padding:10px 12px;border:1px solid #cfd8d3;border-radius:8px}
                    button{margin-top:16px;width:100%;padding:10px 12px;border:0;border-radius:8px;
                           background:#1f8f6c;color:#fff;font-size:14px;cursor:pointer}
                    .hint{margin-top:12px;color:#889;font-size:12px}
                    .err{color:#c0392b;font-size:13px;min-height:18px;margin-top:8px}
                  </style>
                </head>
                <body>
                  <div class="box">
                    <h1>Scorpio OAuth2 认证中心</h1>
                    <p>授权码 / 隐藏式模式需要先登录，再回到授权页。</p>
                    <label>账号</label>
                    <input id="name" value="admin" autocomplete="username"/>
                    <label>密码</label>
                    <input id="pwd" type="password" value="admin123" autocomplete="current-password"/>
                    <div class="err" id="err"></div>
                    <button type="button" onclick="doLogin()">登录</button>
                    <div class="hint">登录成功后将自动继续授权流程</div>
                  </div>
                  <script>
                    async function doLogin() {
                      const err = document.getElementById('err');
                      err.textContent = '';
                      const body = new URLSearchParams({
                        name: document.getElementById('name').value,
                        pwd: document.getElementById('pwd').value
                      });
                      try {
                        const res = await fetch('/oauth2/doLogin', {
                          method: 'POST',
                          headers: {'Content-Type': 'application/x-www-form-urlencoded'},
                          body,
                          credentials: 'include'
                        });
                        const data = await res.json();
                        if (data && Number(data.code) === 200) {
                          location.reload();
                          return;
                        }
                        err.textContent = (data && (data.msg || data.message)) || '登录失败';
                      } catch (e) {
                        err.textContent = e.message || '网络错误';
                      }
                    }
                    document.getElementById('pwd').addEventListener('keyup', (e) => {
                      if (e.key === 'Enter') doLogin();
                    });
                  </script>
                </body>
                </html>
                """;
    }

    /**
     * OAuth 确认授权页。
     *
     * @param clientId 客户端
     * @param scopes   申请 scope
     * @return HTML
     */
    private static String confirmPageHtml(String clientId, List<String> scopes) {
        String scopeText = ObjectUtil.isNull(scopes) ? ""
                : scopes.stream().map(StrUtil::nullToEmpty).collect(Collectors.joining(", "));
        String safeClient = escapeHtml(clientId);
        String safeScope = escapeHtml(scopeText);
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="utf-8"/>
                  <title>Scorpio OAuth2 · 确认授权</title>
                  <style>
                    body{font-family:system-ui,sans-serif;background:#f4f7f5;margin:0}
                    .box{max-width:480px;margin:18vh auto;padding:28px 32px;background:#fff;border-radius:12px;
                         box-shadow:0 8px 28px rgba(15,40,30,.08)}
                    h1{font-size:20px;margin:0 0 16px}
                    .row{margin:8px 0;font-size:14px}
                    .actions{margin-top:22px;display:flex;gap:12px}
                    button{flex:1;padding:10px 12px;border:0;border-radius:8px;font-size:14px;cursor:pointer}
                    .yes{background:#1f8f6c;color:#fff}
                    .no{background:#e8eeeb;color:#334}
                    .err{color:#c0392b;font-size:13px;min-height:18px;margin-top:8px}
                  </style>
                </head>
                <body>
                  <div class="box">
                    <h1>确认授权</h1>
                    <div class="row"><b>应用：</b>%s</div>
                    <div class="row"><b>权限：</b>%s</div>
                    <div class="err" id="err"></div>
                    <div class="actions">
                      <button class="yes" type="button" onclick="yes()">同意</button>
                      <button class="no" type="button" onclick="no()">拒绝</button>
                    </div>
                  </div>
                  <script>
                    async function yes() {
                      const err = document.getElementById('err');
                      err.textContent = '';
                      const qs = location.search.startsWith('?') ? location.search.substring(1) : location.search;
                      try {
                        const res = await fetch('/oauth2/doConfirm', {
                          method: 'POST',
                          headers: {'Content-Type': 'application/x-www-form-urlencoded'},
                          body: qs + (qs ? '&' : '') + 'build_redirect_uri=true',
                          credentials: 'include'
                        });
                        const data = await res.json();
                        if (data && Number(data.code) === 200) {
                          if (data.redirect_uri) {
                            location.href = data.redirect_uri;
                          } else {
                            location.reload();
                          }
                          return;
                        }
                        err.textContent = (data && (data.msg || data.message)) || '授权失败';
                      } catch (e) {
                        err.textContent = e.message || '网络错误';
                      }
                    }
                    function no() {
                      const redirect = new URLSearchParams(location.search).get('redirect_uri');
                      if (!redirect) { history.back(); return; }
                      const u = new URL(redirect);
                      u.searchParams.set('handle', 'refuse');
                      u.searchParams.set('msg', '用户拒绝了授权');
                      const state = new URLSearchParams(location.search).get('state');
                      if (state) u.searchParams.set('state', state);
                      location.href = u.toString();
                    }
                  </script>
                </body>
                </html>
                """.formatted(safeClient, safeScope);
    }

    private static String escapeHtml(@Nullable String raw) {
        if (StrUtil.isBlank(raw)) {
            return "";
        }
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * 写入浏览器会话 Cookie（原始 token，不含 Bearer 空格——避免 Set-Cookie 截断）。
     * 后续由 {@code OauthBrowserTokenFilter} 提升为 Authorization 头。
     */
    private static void writeBrowserSessionCookie() {
        String token = StpUtil.getTokenValue();
        if (StrUtil.isBlank(token)) {
            return;
        }
        String name = StpUtil.getTokenName();
        long timeout = StpUtil.getTokenTimeout();
        StringBuilder cookie = new StringBuilder()
                .append(name).append('=').append(token)
                .append("; Path=/; HttpOnly; SameSite=Lax");
        if (timeout > 0) {
            cookie.append("; Max-Age=").append(Math.min(timeout, Integer.MAX_VALUE));
        }
        SaHolder.getResponse().addHeader("Set-Cookie", cookie.toString());
    }

    /**
     * 按 clientId 查客户端配置（provider / clientId 缺席时返回空）。
     *
     * @param provider 客户端 SPI
     * @param clientId 客户端标识
     * @return 配置或 null
     */
    @Nullable
    private static ClientConfig findClient(@Nullable AuthClientProvider provider, @Nullable String clientId) {
        if (ObjectUtil.isNull(provider) || StrUtil.isBlank(clientId)) {
            return null;
        }
        return provider.findByClientId(clientId);
    }
}
