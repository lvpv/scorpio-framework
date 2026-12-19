# Scorpio Framework 工程规范

> 新 L1 干净仓规范。作者：lvpb。与闸门 A（08）铁律一致。

## 1. Maven

- 坐标：`io.github.lvpv` / `scorpio-framework-{module}`（中央仓库命名空间已按 GitHub 账号 lvpv 验证）
- Maven `groupId` 与 Java 包名故意不一致：POM 只写 `io.github.lvpv`，包名继续 `com.lvpb.scorpio.framework.*`。不要把包名抄进 `<groupId>`
- 版本：`${revision}` + flatten（`validate` 阶段）
- 发布中央仓库：`mvn clean deploy -P release`（GPG 签名 + settings.xml 中 id=central 的门户 Token；日常构建/CI 不带 release profile）
- 三方版本只在 `scorpio-framework-dependencies`
- 功能模块 pom **禁止**声明 JUnit 等 test 依赖（父 POM 已注入 `starter-test`）；**契约测 / 单测跟模块走**（`src/test`）
- **无** `scorpio-framework-test` 聚合仓；跨模块 ArchUnit（零业务表 / 零 Mapper / core 无 AutoConfiguration）挂在 reactor 末模块 `scorpio-framework-datasource`
- lombok 每模块显式 `provided`；其余 core 白名单传递物不重复声明

## 2. 模块与包

- Java 根包：`com.lvpb.scorpio.framework.{module}`
- 配置前缀：`scorpio.{module}`
- 能力模块三件套：`config` / `constant` / `exception`（机制原因枚举，**不是**对外 11 位码表）
- 不预建空目录；单类不成包

## 3. 异常（R15）

| 层 | 类型 | 用途 |
|---|---|---|
| 机制失败 | `FrameworkException` + 模块内原因枚举 | 无 11 位码；日志与调用方分支 |
| 系统错误 | `ServerException` + core 共享码 | web 映射 5xx，正文脱敏 |
| 协议/业务结果 | `BusinessException` + `ExceptionCode` | 11 位码；多数 HTTP 200 |
| 不明异常 | 原样上抛 | web 收成 500 固定文案 |

能力模块**禁止**再建对外 `XxxExceptionCode` 码表。协议级共用码只在 `CoreExceptionCode`。

### 3.1 SPI 缺席（约定大于配置）

**不**使用 core 级 `@RequireSpi` / 统一扫描器（已移除）。各能力模块自行：

1. `*AutoConfiguration` 实现 `SmartInitializingSingleton`
2. 在 `afterSingletonsInstantiated`（或等价装配点）按本模块条件检查必需 Bean / 依赖
3. 缺席时抛 `FrameworkException(本模块 Reason.*_REQUIRED)`，文案写清「实现并注册 / 或关闭 enabled」
4. 可选依赖：日志 warn + 降级（S-Degrade）或提供默认实现（S-Default）；条件性 S-Fail（如仅 RELIABLE / DATABASE）写在配置类分支里

策略语义仍对齐闸门 A R4；**表达方式**以各模块约定实现为准，不强制注解声明。

## 4. 零表（R5）

生产 jar 零 `@TableName`、零 Mapper、零自动建表。DDL 脚本可由使用方执行。

## 5. 装配

- core：**无** Boot 自动装配、**无**统一 `*Configuration` 入口（依赖传递引入即可）
- 能力模块：`@AutoConfiguration` + 本模块 imports；不强制 `@Import` core
- 防线类（oauth/sso/datapermission/open）缺省关
- **尽量不用 `EnvironmentPostProcessor`**：约定大于配置、依赖即开关
  - crypto：显式配 `scorpio.crypto.master-key` / `global-key`（不自举）
  - datasource：禁止 `druid-spring-boot-*-starter`，用裸 `druid` + dynamic-ds
  - job：需要调度才引入本模块；`enabled=false` 不替代「别引 jar」

## 6. 代码风格

- JSpecify `@NonNull` / `@Nullable`；lombok.config 已配置 copyable
- 禁止原始 `== null`（热路径 ThreadLocal 豁免并注释）
- 文件头：说明 + `@author lvpb` + `@since` 日期
- 注释：不啰嗦，但**属性与方法必须有 Javadoc**（含 `@param` / `@return` / 枚举常量说明）；类注释可精炼，禁止无注释的公开 API
- 零报错零警告
- 测试方法英文驼峰 + 中文 Javadoc

## 7. 依赖白名单

三方版本只在 `scorpio-framework-dependencies`。父 POM 不再单独钉 logback。

构建期 `maven-enforcer-plugin` 要求 Java 21，并禁止 `mybatis-plus-spring-boot3-starter` 进入 classpath。

直接依赖的收紧（Redis、Quartz、crypto 改为 optional）按 `docs/02-syntheses/19` 的 FR-1 进行。新增非 optional 依赖前先改那份白名单说明。

L3 模块 outbound、websocket、plugin 缺省关闭，使用方必须写 `scorpio.<module>.enabled=true`。

## 8. 一模块一验收（R14）

契约测试绿 → **独立 example 工程**（如 `scorpio-identity-example` / `scorpio-example-admin`）验收 → 下一模块。

本仓**不再**内嵌 `examples/`；验证不进 L1 干净仓。

社交登录在 `scorpio-framework-social`（外部 IdP）；oauth 只换票；绑定/配置表在业务 SPI。

> AI生成
