> 完整说明见文档站：[Mechanism Atlas · datasource](https://lvpv.github.io/scorpio-framework-docs/modules/datasource/)

# scorpio-framework-datasource

多源治理（dynamic-ds）+ 驱动白名单 + 方言 + 多库 Flyway 编排。

## 约定（依赖纪律）

- 本模块使用裸 `com.alibaba:druid`（**不要**引入 `druid-spring-boot-3/4-starter`）。
- 父 POM enforcer 已禁 Druid starter：与 dynamic-ds 同场时 starter 会按 `spring.datasource.type` 建空池拖死 JVM。
- 需要连接池实现类时用裸 Druid 或 Hikari；动态源配置走 `spring.datasource.dynamic.*`。
