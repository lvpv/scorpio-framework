# scorpio-framework-oauth

```
SaOAuth2DataLoader（库表客户端）
  └─ /oauth2/token
       ├─ password      PasswordGrantHandler（验身+会话，父类发 AT）
       ├─ sms_code      SmsCodeGrantHandler（自定义）
       ├─ qr_code       QrCodeGrantHandler（自定义）
       ├─ social        SocialGrantHandler（优先 SocialLoginService.requireBound）
       ├─ refresh_token RefreshTokenGrantHandler（新 Sa≡AT，旧票宽限）
       ├─ authorization_code（官方）
       └─ /oauth2/client_token（凭证）
```

一套票：access_token = Sa-Token 会话 token（Strategy 互通）。

### 会话模型（Sa≡AT）

| 概念 | 规则 |
|---|---|
| Sa 会话 ≡ AT | 值相同；寿命=客户端 **access** |
| RT | 客户端 **refresh**；同 refresh_token = 一次登录 |
| 记住我 | **仅前端存储**；不拉长服务端 TTL；表单 `remember_me=true` |
| 刷新 | **新 Sa/AT 值**；旧票保留至自然过期 |
| 登出/踢人 | 按 refresh_token 整组清理 |

### AT/RT `extraData` 类型（`OauthTokenExtra`）

| 键 | 类型 |
|---|---|
| `username` / `clientId` | `String` |
| `tenantId` / `userId` | `Long` |
| `rememberMe` | `Boolean` |

写入必须按上表；读取走 `OauthTokenExtra` / `TokenSessionAttrs`（门闩 `AttrValues`）：缺省可空，类型不对直接失败（`Number→Long` 仅兼容反序列化）。

## 包

| 包 | 职责 |
|---|---|
| `constant` | 路径/参数、grant 名、授权页业务码 |
| `grant` | 各 GrantTypeHandler |
| `session` | `OauthSessionService` / `OauthRefreshContext` / `OauthTokenExtra` |
| `endpoint` | 协议 HTTP；`getRedirectUri` → ActionResult |
| `strategy` | 互通 + AT TTL 对齐 |
| `client` | access/refresh 寿命、并发覆盖 |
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
3. 实现 `OauthUserAuthenticator`（含 `loadActiveUser`；社交绑定真源见下）
4. 管理端/第三方均 `POST /oauth2/token`；辅助接口 `/auth/login-options`、`/auth/logout`、`/auth/access`

### grant_type=social

- 表单：`platform`、`social_user_id`（先由业务 `/social/*` 换码得到）
- 已装配 `scorpio-framework-social`：`requireBound` + `loadActiveUser`
- 未装配：回落 `authenticateSocial`
