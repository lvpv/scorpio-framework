# scorpio-framework-oauth

从零最小 OAuth2-Server（官方前后端分离）。

- [oauth2-server](https://sa-token.com/oauth2/oauth2-server.html)
- [oauth2-h5](https://sa-token.com/oauth2/oauth2-h5.html)
- [oauth2-interworking](https://sa-token.com/oauth2/oauth2-interworking.html)

## 本步提供

| 能力 | 来源 |
|---|---|
| `/oauth2/*` 协议分发 | 官方 Server |
| `POST /oauth2/getRedirectUri` | 官方 H5 |
| Strategy 会话互通 + 401/411 JSON | interworking + H5 |
| `AuthClientProvider` SPI | 客户端加载（yml 兼底） |

## 尚未提供（后续逐步加）

- userinfo
- 自定义 grant
- Cookie→Bearer 浏览器 Filter

## 接入

1. 依赖本模块，`scorpio.oauth.enabled=true`
2. 实现 `AuthClientProvider`，或配 `sa-token.oauth2-server.clients.*`
3. 业务先 `AuthSession.login`，前端再调 `getRedirectUri`
4. 白名单放行 `/oauth2/**`

## 流程

```text
业务登录 → POST /oauth2/getRedirectUri
  401 need login
  411 need confirm → POST /oauth2/doConfirm?build_redirect_uri=true
  200 + redirect_uri（带 code）
→ 客户端 /oauth2/token 换双 token
```
