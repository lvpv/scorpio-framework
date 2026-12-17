> 完整说明见文档站：[Mechanism Atlas · social](https://lvpv.github.io/scorpio-framework-docs/modules/social/)

# scorpio-framework-social

外部 IdP 社交登录机制（**不是**本系统 OAuth2 Server）。无 JustAuth；HTTP 用 JDK `HttpClient`，JSON 用 core `JsonUtils`。

## 能力

| API | 用途 |
|---|---|
| `SocialLoginService.authorize` | 跳转第三方（带 state） |
| `complete` / `exchange` | 授权码 → 档案 + 是否已绑定 |
| `requireBound` | 已绑定用户（oauth `grant_type=social` / SSO 复用） |
| `loginByCode` / `loginByOpenId` | **纯 auth** 建 Sa 会话 |
| `bind` / `unbind(userId,…)` | 绑定维护；解绑校验归属 |

## SPI（业务实现）

- `SocialAccountStore`：**必填**（绑定表）
- `SocialPlatformConfigSource`：可选；或用 yml `scorpio.social.platforms.*`
  - 多源：**业务 SPI（order 默认 0）> yml（最低）**；先命中完整配置先用，**不合并**

## 内置平台（枚举 {@code SocialPlatform}）

- `DINGTALK` · `GITEE`（yml `platforms` 的 key 为枚举名；非法 key 绑定失败 / 忽略）

## 接入

```yaml
scorpio:
  social:
    enabled: true
    http-timeout-ms: 15000          # 全局调用 IdP 超时；默认 15000
    platforms:
      DINGTALK:
        client-id: ...
        client-secret: ...
        redirect-uri: https://app/social/dingtalk/callback
        # http-timeout-ms: 20000    # 可选，覆盖全局
      GITEE:
        client-id: ...
        client-secret: ...
        redirect-uri: https://app/social/gitee/callback
```

### 纯 auth

业务 Controller：`authorize` → 第三方回调 → `loginByCode`（内部 `AuthSession`，**不改** auth 模块）。

### oauth（两段式）

1. 业务 `/social/*`：`authorize` / `complete` → 得到 `platform` + `openId`
2. `POST /oauth2/token`，`grant_type=social`，表单参 `platform` + `social_user_id`
3. `SocialGrantHandler`：`requireBound` → `OauthUserAuthenticator.loadActiveUser` 后发 AT/RT

未开 `scorpio.social` 时 grant 回落 `authenticateSocial`。
