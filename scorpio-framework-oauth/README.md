# scorpio-framework-oauth

```
SaOAuth2DataLoader（库表客户端）
  └─ /oauth2/token
       ├─ password      PasswordGrantHandler（验身+会话，父类发 AT）
       ├─ sms_code      SmsCodeGrantHandler（自定义）
       ├─ qr_code       QrCodeGrantHandler（自定义）
       ├─ social        SocialGrantHandler（自定义）
       ├─ authorization_code / refresh_token（官方）
       └─ /oauth2/client_token（凭证）
```

一套票：access_token = Sa-Token 会话 token（Strategy 互通）。

## 包

| 包 | 职责 |
|---|---|
| `constant` | 路径/参数、grant 名、授权页业务码 |
| `grant` | GrantLoginSupport + 各 GrantTypeHandler |
| `endpoint` | 协议 HTTP；`getRedirectUri` → ActionResult |
| `strategy` | 互通 + 授权页业务码 |
| `client` | access/refresh 寿命 |
| `spi` | 验身、userinfo |
| `config` | 装配 |

## 授权页业务码（HTTP 200）

| 码 | 前端 |
|----|------|
| `10010020001` AUTHORIZE_NEED_LOGIN | 跳统一登录 |
| `10010020002` AUTHORIZE_NEED_CONFIRM | 确认授权 |
| `200` + `data.redirectUri` | 跳回调 |

## 接入

1. `scorpio.oauth.enabled=true`
2. `SaOAuth2DataLoader` + 客户端 `allowGrantTypes` 含对应 grant
3. 实现 `OauthUserAuthenticator`
4. 管理端/第三方均 `POST /oauth2/token`；辅助接口 `/auth/login-options`、`/auth/logout`、`/auth/access`
