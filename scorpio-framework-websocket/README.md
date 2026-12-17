> 完整说明见文档站：[Mechanism Atlas · websocket](https://lvpv.github.io/scorpio-framework-docs/modules/websocket/)

# scorpio-framework-websocket

Netty 实时通道。`scorpio.websocket.enabled` 缺省 `false`。打开后：

- 没有 `RealtimeAuthenticator` 时不监听端口。推送和 `kick` 抛 `FrameworkException(WEBSOCKET_AUTHENTICATOR_REQUIRED)`。
- `router` 为 `auto`（缺省）、`local` 或 `redis`。`auto` 在没有 `RedissonClient` 时用本地路由。`redis` 没有客户端则启动失败。`local` 有 Redis 也不升级。
- Redis 档：会话索引 `scorpio:ws:session:{tenant}:{user}`；用户/会话定向走 `scorpio:ws:node:{nodeId}`；频道与踢线仍广播。本地已投成功则发布失败不双投。
- `allowed-origins` 空=不校验；非空则 Origin 精确匹配。
- `LocalRealtimePresence`：本节点快照；有索引时 `online()` 可看跨节点。
- Micrometer 可选：在场时同步 `scorpio.websocket.*` 计数。
- 依赖：core + netty 硬；`redisson` / `micrometer-core` optional。不传递 cache starter。零 auth 依赖。

Sa-Token 适配器在 **auth** 模块（optional 依赖本模块）：`SaTokenRealtimeAuthenticator` + 登出/踢人/顶人调 `kick`。

本仓库没有 `examples/`。契约在 `src/test`（EmbeddedChannel / ContextRunner / 假总线）。

后置：身份中心强制下线/扫码/进度接 Push；authenticate/checkAlive 超时隔离。
