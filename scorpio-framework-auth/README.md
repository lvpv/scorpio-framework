# scorpio-framework-auth

Sa-Token 会话薄壳：建会话 / 鉴权 / ApiKey / IP / Policy / 动态配置。  
**不负责**验密与登录编排（identity / oauth）；**Sign** 归 `protection`。

## 接入

1. 依赖本模块  
2. 实现唯一 `AuthProvider`（权限 / 角色；可选用户快照、封禁回源）  
3. 可选：`AuthConfigProvider`、`ApiKeyProvider`、`IpAccessRuleSource`、`ExcludePathContributor`

## 全局登录与注解

| 开关 | 行为 |
|---|---|
| `scorpio.auth.global-check=true`（默认） | `SaInterceptor` 对非白名单路径 `checkLogin`；**支持 `@SaIgnore`** |
| `false` | 仅 `@SaCheckLogin` / `@SaCheckPermission` 等注解 |

白名单：内置路径 + `scorpio.auth.exclude-urls` + `ExcludePathContributor`。

Filter（`SaServletFilter`）只做 Policy 匿名与 ApiKey 形态校验；会话登录不在 Filter。

## ApiKey

- 校验回源：`ApiKeyProvider` + 官方插件  
- 管理薄封装：`AuthApiKey.createAndSave / save / delete / listByLoginId`（写 Sa-Token Dao；业务库双写自行落库）  
- 接口鉴权用 **`@SaCheckApiKey`**，不要与 `@SaCheckPermission` 混用（ApiKey 不建立 Stp 会话）  
- 前缀：`sa-token.api-key.prefix`（默认 `AK-`）

## 会话 API（`AuthSession`）

- 登录 / 注销 / 踢人 / 顶人 / 切租户 / 续签 / 二级认证  
- 封禁：`disable` / `untieDisable` / `isDisable`  
- 在线：`listTokenValues` / `searchTokenValues` / `isLogin` / `currentTokenInfo`  
- 权限：`refreshPermissions` / `invalidatePermissionCache`

业务验密成功后再 `authSession.login(...)`；禁止直接 `StpUtil.login`。

## 事件（需 `EventBus`）

`AuthLoginSuccessEvent` / `AuthLoginFailureEvent` / `AuthUserLogoutEvent` / `AuthUserKickoutEvent` / `AuthUserReplacedEvent`
