> 完整说明见文档站：[Mechanism Atlas · auth](https://lvpv.github.io/scorpio-framework-docs/modules/auth/)

# scorpio-framework-auth

Sa-Token 会话薄壳：建会话 / 鉴权 / ApiKey / IP / Policy / 动态配置。  
**不负责**验密与登录编排（identity / oauth）；**Sign** 归 `protection`。

## 接入

1. 依赖本模块  
2. 实现唯一 `AuthProvider`（权限 / 角色；可选用户快照、封禁回源）  
3. 可选：`AuthConfigProvider`、`ApiKeyProvider`、`IpAccessRuleSource`、`ExcludePathContributor`

## 配置面（与官方对齐）

运行时**只有**官方一颗 `SaTokenConfig`（`sa-token.*` yml 绑定）。auth 用官方方式二就地改；**禁止**再 `@Primary` 换一份。

优先级（低 → 高）：

`官方构造默认 < auth 填空产品默认 < sa-token.yml < auth 钉死 < oauth 覆盖(autoRenew) < DB SPI（仅 7 字段）`

| 分层 | 字段 |
|---|---|
| **钉死** | `tokenName=Authorization`、`tokenPrefix=Bearer`、`isReadHeader=true`、`isReadBody=false`（yml 盖不掉；头名可走 DB + 重启） |
| **填空**（yml 未写才填） | `isReadCookie=false`、`isConcurrent=false`、`isShare=true` |
| **SPI 热刷** | `timeout`、`activeTimeout`、`concurrent`、`share`、`maxLoginCount` |
| **SPI 仅 bootstrap** | `tokenName`、`tokenPrefix` |

### 使用矩阵

| 场景 | `autoRenew` | 说明 |
|---|---|---|
| 仅 auth，无 DB | 官方默认 `true`（可被 yml 改） | 续的是 **activeTimeout**，不是绝对 `timeout` |
| 仅 auth + DB SPI | 同上；SPI 不管 `autoRenew` | 热刷 5 项可运营 |
| auth + oauth | oauth 强制 `false`（高于 yml） | AT 绝对寿命；续命靠 RT / `renewTimeout` |
| auth + oauth + DB | SPI 热刷 timeout 等仍生效；`refresh()` **冲不掉** `autoRenew=false` | |

记住我：业务侧 `StpUtil.renewTimeout`，不依赖 `autoRenew`。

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
- 返回 `SessionToken`：`tokenValue` / `tokenName` / `tokenPrefix` / `expiresInSeconds` / `userId` / `tenantId` / `payload`  
- 封禁：`disable` / `untieDisable` / `isDisable`  
- 在线：`listTokenValues` / `searchTokenValues` / `isLogin` / `currentTokenInfo`  
- 权限：`refreshPermissions` / `invalidatePermissionCache`

业务验密成功后再 `authSession.login(...)`；禁止直接 `StpUtil.login`。

## 事件（需 `EventBus`）

`AuthLoginSuccessEvent` / `AuthLoginFailureEvent` / `AuthUserLogoutEvent` / `AuthUserKickoutEvent` / `AuthUserReplacedEvent`
