> 完整说明见文档站：[Mechanism Atlas · oauth](https://lvpv.github.io/scorpio-framework-docs/modules/oauth/)

# scorpio-framework-oauth

```
SaOAuth2DataLoader（库表客户端）
  └─ /oauth2/token
       ├─ password      PasswordGrantHandler（验身+会话，父类发 AT）
       ├─ sms_code      SmsCodeGrantHandler（自定义）
       ├─ qr_code       QrCodeGrantHandler（自定义）
       ├─ social        SocialGrantHandler（优先 SocialLoginService.requireBound）
       ├─ refresh_token RefreshTokenGrantHandler（新 Sa≡AT，旧票宽限）
       ├─ device_code   DeviceCodeGrantHandler（RFC 8628 URN）
       ├─ authorization_code（官方 + PKCE，challenge/verifier 必填）
       └─ /oauth2/client_token（凭证）
```

一套票：access_token = Sa-Token 会话 token（Strategy 互通）。

### 与 auth 配置面

启用本模块（`scorpio.oauth.enabled=true`）时，`OauthAuthSettingsOverlay` 强制 `autoRenew=false`（高于 yml）。  
仅 auth 进程不引入本模块则保持官方默认可配。详见 `scorpio-framework-auth` README 使用矩阵。

### 会话模型（Sa≡AT）

| 概念 | 规则 |
|---|---|
| Sa 会话 ≡ AT | 值相同；寿命=客户端 **access** |
| RT | 客户端 **refresh**；同 refresh_token = 一次登录 |
| 记住我 | **仅前端存储**；不拉长服务端 TTL；表单 `remember_me=true` |
| 刷新 | **新 Sa/AT 值**；旧票保留至自然过期 |
| 登出/踢人 | 按 refresh_token 整组清理 |

### OIDC / PKCE / Introspection（本模块增强）

| 能力 | 说明 |
|---|---|
| id_token | scope 含 `oidc` 时签发；**RS256**（`ScorpioOidcScopeHandler`） |
| JWKS | `GET /oauth2/jwks` |
| Discovery | `GET /.well-known/openid-configuration` |
| PKCE | 授权码绑定 `code_challenge`；换票校验 `code_verifier`（S256/plain） |
| Introspect | `POST /oauth2/introspect`（RFC 7662，access_token） |
| Device Code | `POST /oauth2/device_authorization` → 用户 `POST /oauth2/device/confirm` → 换票（Discovery 报 RFC URN；短名亦可） |
| private_key_jwt | `client_assertion` + 客户端 `clientPublicKeyPem`（`ScorpioClientModel`） |
| 密钥持久化 | `scorpio.oauth.oidc.key-store-dir` → `oidc-rsa.json` |
| openid / unionid | 官方 ScopeHandler；openid 算法仍走 `SaOAuth2DataLoader` |

配置：

```yaml
scorpio:
  oauth:
    enabled: true
    oidc:
      enabled: true
      issuer: http://127.0.0.1:19102   # 空则按请求推导
      id-token-timeout: 600
      key-store-dir: ${user.home}/.scorpio/oauth-oidc
    pkce:
      enabled: true
      required: false                 # true=强制公开客户端带 challenge
    device:
      enabled: true
      code-timeout: 600
      interval: 5
```

客户端签约需含 `openid` / `oidc`（及业务需要的 `profile` 等）；Device 管理端勾「设备码」即可（库内短名，运行时自动兼容 URN）；`private_key_jwt` 需登记公钥 PEM。

### AT/RT `extraData` 类型（`OauthTokenExtra`）

| 键 | 类型 |
|---|---|
| `username` / `clientId` | `String` |
| `tenantId` / `userId` | `Long` |
| `rememberMe` | `Boolean` |

## 包

| 包 | 职责 |
|---|---|
| `constant` | 路径/参数、grant 名、授权页业务码 |
| `grant` | 各 GrantTypeHandler |
| `session` | `OauthSessionService` / `OauthRefreshContext` / `OauthTokenExtra` |
| `endpoint` | 协议 HTTP；OIDC discovery/JWKS；introspect |
| `oidc` | RSA 密钥、Discovery、OidcScopeHandler |
| `pkce` | PKCE 绑定与 DataGenerate 包装 |
| `strategy` | 互通 + AT TTL 对齐 |
| `client` | access/refresh 寿命、并发覆盖 |
| `spi` | 验身、userinfo |
| `config` | 装配 |

## 接入

1. `scorpio.oauth.enabled=true`
2. `SaOAuth2DataLoader` + 客户端 `allowGrantTypes` / `contractScopes`（含 `oidc` 才发 id_token）
3. 实现 `OauthUserAuthenticator`；可选 `OauthUserInfoLoader`（userinfo + id_token claims）
4. 管理端/第三方均 `POST /oauth2/token`
