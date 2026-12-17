> 完整说明见文档站：[Mechanism Atlas · crypto](https://lvpv.github.io/scorpio-framework-docs/modules/crypto/)

# scorpio-framework-crypto

算法双栈 + FPC1 持久化密文 + 租户信封 + 脱敏。

## 密钥约定（不自举）

框架**不会**在启动时生成或写入密钥文件。使用方须显式提供：

```yaml
scorpio:
  crypto:
    master-key: ${SCORPIO_CRYPTO_MASTER_KEY}   # Base64，16/24/32 字节
    global-key: ${SCORPIO_CRYPTO_GLOBAL_KEY}   # Base64；无租户 SPI 时的兜底
    global-key-id: global                     # 可选
```

也可用环境变量 / 密钥管理 / `spring.config.import` 导入已有 properties。缺 `master-key` 时租户信封不可用；缺 `global-key` 且无 `CryptoKeyProvider` 时加密 fail-closed。
