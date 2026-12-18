# Scorpio Framework

L1 机制框架（Boot 4.2.1 / Java 21）。当前版本 **1.0.0**。

## 文档

完整安装、用法、SPI 与示例见独立文档站 **Mechanism Atlas**：

- 站点：<https://lvpv.github.io/scorpio-framework-docs/>
- 源码：<https://github.com/lvpv/scorpio-framework-docs>

## 构建

```bash
mvn -q verify
```

本地安装供业务项目引用：

```bash
mvn -DskipTests install
```

验收与联调使用仓库外独立 example（如 `scorpio-identity-example`），本仓不含 `examples/`。

## 规范

见 [CONVENTIONS.md](./CONVENTIONS.md)。

## 发布

中央仓库发布流程、修改说明与异机操作手册见 [PUBLISHING.md](./PUBLISHING.md)。
旧基线项目同步、坐标迁移与异机接管见 [MIGRATION.md](./MIGRATION.md)。

> AI生成
