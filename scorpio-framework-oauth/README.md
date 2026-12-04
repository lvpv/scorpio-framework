# scorpio-framework-oauth

OAuth2-Server 最小接入（对齐 Sa-Token **前后端分离**）。

参考：

- [oauth2-h5](https://sa-token.com/oauth2/oauth2-h5.html)
- [oauth2-interworking](https://sa-token.com/oauth2/oauth2-interworking.html)

## 心智

```text
1. 业务前端登录 → AuthSession.login（auth 模块）
2. 前端授权页 POST /oauth2/getRedirectUri
   - 401 need login
   - 411 need confirm → POST /oauth2/doConfirm?build_redirect_uri=true
   - 200 + redirect_uri（带 code）
3. 客户端用 code 调后端 /oauth2/token 换双 token
4. access_token 与登录会话互通
```

授权页在**前端主机**；`/oauth2/token`、`/oauth2/refresh`、`getRedirectUri` 在**后端**。

## 接入

1. 依赖本模块，`scorpio.oauth.enabled=true`
2. 实现 `AuthClientProvider`，或配置 `sa-token.oauth2-server.clients.*`
3. 业务提供登录（`AuthSession`）；授权走 H5 `getRedirectUri`
4. 白名单放行 `/oauth2/**`（含 `getRedirectUri`）

## 本模块提供

| 能力 | 说明 |
|---|---|
| `/oauth2/*` 协议分发 | authorize/token/refresh/doConfirm… |
| `POST /oauth2/getRedirectUri` | H5 授权状态机 |
| `/oauth2/userinfo` | 用户声明 |
| `createAccessToken` 互通 | access_token = 会话 token |
| `AuthClientProvider` | 客户端数据源 |

**不提供**：服务端 HTML 登录页、短信/社交等自定义 grant 编排。

## 开关

- `scorpio.oauth.enabled`
- `scorpio.oauth.protocol-endpoint-enabled`（默认 true）
