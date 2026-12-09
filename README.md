# Scorpio Framework

L1 机制框架干净仓（Boot 4.1.2 / Java 21）。

## 当前进度

- B0：core + dependencies + parent + test
- 后续按 `../docs/02-syntheses/08-闸门A-L1理想态与迁入方案.md` 第 7 节顺序推进

## 构建

```bash
mvn -q verify
```

验收与联调使用仓库外的独立 example（如 `scorpio-identity-example`），本仓不含 `examples/`。

## 规范

见 [CONVENTIONS.md](./CONVENTIONS.md)。
