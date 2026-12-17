> 完整说明见文档站：[Mechanism Atlas · job](https://lvpv.github.io/scorpio-framework-docs/modules/job/)

# scorpio-framework-job

L1 调度薄壳：消费 Spring Boot Quartz `Scheduler`，**不**注册 `@Primary SchedulerFactoryBean`。

## 约定（依赖即开关）

- **需要调度**：引入本模块（传递 `spring-boot-starter-quartz`），按下方分档配置。
- **不需要调度**：不要引入本模块。不要靠 `scorpio.job.enabled=false`「假装没引入」——该开关只停 Scorpio 侧装配，**不会**自动排除 Boot `QuartzAutoConfiguration`。
- 若 classpath 上必须暂时留着 job / quartz，自行配置：
  `spring.autoconfigure.exclude=org.springframework.boot.quartz.autoconfigure.QuartzAutoConfiguration`。

## 分档

| profile | Quartz | 台账 | 数据源 |
|---|---|---|---|
| `memory`（默认） | RAM JobStore | 进程内 Store | 不需要 |
| `jdbc`（显式） | JDBC JobStore | 使用方提供 `JobConfigStore` / `JobLogStore` | 必需 |

`scorpio.job.profile` 须与 `spring.quartz.job-store-type` 对齐；未写官方键时 jdbc 档会补 `jdbc`。

## 业务怎么用（对齐 yudao）

1. 写一个 Spring Bean，实现 `JobHandler`，只关心 `execute`：

```java
@Component
public class OrderTimeoutCloseHandler implements JobHandler {
    @Override
    public JobResult execute(JobContext ctx) {
        return JobResult.ok();
    }
}
```

处理器名默认是 Bean 名（`orderTimeoutCloseHandler`）。要自定义：`@JobHandlerAnnotation("order-timeout-close")` 或 `@Component("order-timeout-close")`。

2. **不要**在业务里调 `JobScheduleService.create`。到管理后台「定时任务」从处理器目录选择 + Cron/ONCE，提交时由 **身份中心 JobService** 写台账并登记 Quartz。失败告警可填 Webhook URL。

## 红线

- 任务只能引用 `JobHandler` 白名单 code
- 重试次数走 Trigger `scorpioRetryAttempt`，禁止 `getRefireCount()`
- `SKIP_IF_RUNNING` 用 TriggerListener veto，不拉 Redis / protection
- 对账：停用任务 pause，jdbc 台账为空不删集群 Job
- 无业务表、无 HTTP、无 JDBC 实现

短注册面：`JobScheduleService`（create/update/delete/pause/resume/triggerNow/pauseTenant）。
