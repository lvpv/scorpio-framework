# Scorpio Framework 工程规范

> 新 L1 干净仓规范。作者：lvpb。与闸门 A（08）铁律一致。

## 1. Maven

- 坐标：`com.lvpb.scorpio` / `scorpio-framework-{module}`
- 版本：`${revision}` + flatten（`validate` 阶段）
- 三方版本只在 `scorpio-framework-dependencies`
- 功能模块 pom **禁止**声明 JUnit 等 test 依赖；测试集中在 `scorpio-framework-test`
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

## 4. 零表（R5）

生产 jar 零 `@TableName`、零 Mapper、零自动建表。DDL 脚本可由使用方执行。

## 5. 装配

- core：普通 `@Configuration`，无 Boot 自动装配
- 能力模块：`@AutoConfiguration` + imports；`@Import(ScorpioCoreConfiguration.class)`
- 防线类（oauth/sso/datapermission/open）缺省关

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

契约测试绿 → `examples/generic-<module>` → `examples/lowcode-slice` → 下一模块。
