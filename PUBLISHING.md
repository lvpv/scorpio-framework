# Scorpio Framework 中央仓库发布指南

> 适用版本：1.0.0 起。坐标 `io.github.lvpv`，许可证 Apache-2.0。
> 日常构建（`mvn verify`）与 CI 不受发布配置影响；发布仅在显式 `-P release` 时启用。
> 持有发布前旧基线（`com.lvpb.scorpio`）的机器请先读 [MIGRATION.md](./MIGRATION.md) 完成同步与迁移。

## 1. 修改说明（2026-12-18，首发准备）

本次改造使仓库具备发布到 Maven 中央仓库（central.sonatype.com 门户通道）的能力：

| 变更 | 内容 |
|---|---|
| 坐标迁移 | 31 个 POM 的 groupId 由 `com.lvpb.scorpio` 改为 `io.github.lvpv`（中央仓库命名空间按 GitHub 账号 lvpv 验证）。**Java 根包 `com.lvpb.scorpio.framework.*` 不变**，业务代码零改动 |
| 发布元数据 | 根聚合、`scorpio-framework-parent`、`scorpio-framework-dependencies` 三个顶层 POM 补齐 `url` / `licenses` / `developers` / `scm`；能力模块经 parent 继承获得 |
| release profile | 三个顶层 POM 各含一份 `release` profile：maven-source-plugin 3.3.1、maven-javadoc-plugin 3.11.2（doclint none、UTF-8）、maven-gpg-plugin 3.2.7、central-publishing-maven-plugin 0.8.0（`autoPublish=false`、`waitUntil=validated`） |
| LICENSE | 仓库根新增 Apache-2.0 全文 |
| 规范同步 | CONVENTIONS.md §1 坐标与发布命令更新 |

验证记录：`mvn clean package -P release -Dgpg.skip=true -DskipTests` 31/31 模块成功，sources/javadoc jar 齐备；`mvn clean verify` 31/31 成功，455 个测试全绿。

说明：Spring Boot 4.x 的 starter-parent 已将 `spring-boot-maven-plugin` 置于 pluginManagement，本仓模块未声明该插件，产出的本就是普通库 jar，无需处理 repackage。

## 2. 发布流程总览

```mermaid
graph TD
  A[预热 GPG passphrase 缓存 见 3.5] --> B[mvn clean deploy -P release 逐模块 GPG 签名]
  B --> C[上传 Sonatype 门户 staging]
  C --> D[门户自动校验 VALIDATED]
  D --> E[人工在门户点 Publish]
  E --> F[约 30 分钟同步 repo.maven.apache.org]
```

**Release 版本一经 Publish 永久不可修改、不可删除。** 上传（deploy）本身不公开，Publish 才公开。

## 3. 其他电脑上的操作手册

在新机器上从零配置到可发布，按以下顺序执行。命名空间与账号绑定，**无需重新验证**。

下文命令以 Windows / PowerShell 为主。本仓库维护用的 macOS 机器见 **§3.7**，不要把 `winget`、`pinentry-w32.exe`、`$env:TEMP` 原样抄到 Mac 上。

**前置（代码同步）**：新机器 clone/pull 的仓库必须包含发布配置提交（根 `pom.xml` 含 `central-publishing-maven-plugin` 与 `release` profile）。自检：`Select-String -Path pom.xml -Pattern central-publishing` 有命中即具备；若无，先在持有发布配置的机器上 push，再在本机 pull。

### 3.1 环境准备

- JDK 21+、Maven 3.9+、Git。
- 先查 GPG 程序是否可用：`gpg --version`。**新机器没有 GPG 密钥是正常状态**（密钥按 §3.3 新建或迁移，无需从旧机器带任何东西）；若连 gpg 程序也没有：Windows 推荐 `winget install GnuPG.Gpg4win`（或官网下载安装），装完重开终端；也可用 Git for Windows 自带 gpg（见下）。
- GPG 二选一：
  - Git for Windows 自带 GnuPG（`<Git安装目录>\usr\bin\gpg.exe`），或安装 Gpg4win / 系统 gnupg。
  - **Git 自带 gpg 的两个坑**：
    1. 从 PowerShell 调用时须把 `<Git安装目录>\usr\bin` 加入当前会话 PATH，否则 keyboxd 因找不到 msys DLL 报 `error running '/usr/lib/gnupg/keyboxd'`；
    2. 无终端环境报 `cannot open 'no tty'` 时，在可见终端窗口中执行，或在 `~/.gnupg/gpg-agent.conf` 写入 `pinentry-program <Git目录>/usr/bin/pinentry-w32.exe`（正斜杠）后 `gpgconf --kill gpg-agent`。
- 网络：central.sonatype.com、keyserver.ubuntu.com 为境外站点，按所在网络环境决定是否走代理；国内 Maven 镜像（如阿里云）应直连。

### 3.2 门户账号与 Token

1. 用 **GitHub 账号 lvpv** 登录 https://central.sonatype.com （命名空间绑定登录账号；换登录方式会被视为不同账号）。
2. 确认 View Namespaces 中 `io.github.lvpv` 为 Verified（该账号下已验证，新机器登录即可见）。
3. 头像 → View Account → **Generate User Token**，得到 username/password 一对。每台机器可各自生成。

### 3.3 GPG 密钥（二选一）

**方案 A：迁移现有密钥（推荐，保持签名身份一致）**

旧机器导出私钥（含 passphrase 保护，仍须通过加密渠道传输，勿走明文聊天/网盘公开链接）：

```powershell
gpg --export-secret-keys --armor B5D4CEBD80BC8415 > scorpio-secret.asc
```

新机器导入后删除中转文件：

```powershell
gpg --import scorpio-secret.asc
gpg --list-secret-keys   # 确认出现 rsa4096/B5D4CEBD80BC8415
```

**方案 B：新机器生成新密钥**（中央仓库接受同一命名空间下的任意有效密钥）

```powershell
gpg --quick-gen-key "lvpb <lvpv@users.noreply.github.com>" rsa4096 sign never
gpg --list-secret-keys --keyid-format long   # 记下指纹
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys <40位指纹>
```

公钥必须能在公共密钥服务器检索到（Sonatype 验签时联网取公钥）。上传后可用
`https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x<keyId>` 验证（搜索索引可能延迟几分钟，按指纹直查为准）。

**passphrase 缓存配置（建议两台机器都做）**：`~/.gnupg/gpg-agent.conf` 追加以下内容后执行 `gpgconf --kill gpg-agent`：

```
default-cache-ttl 7200
max-cache-ttl 28800
```

原因：deploy 的 batch 签名不弹密码框，完全依赖 agent 缓存，见 §3.5。

### 3.4 settings.xml

在 Maven 的 `conf/settings.xml`（或 `~/.m2/settings.xml`）`<servers>` 段加入，**id 必须是 `central`**（与插件 `publishingServerId` 一致）：

```xml
<server>
  <id>central</id>
  <username>门户Token的username</username>
  <password>门户Token的password</password>
</server>
```

### 3.5 构建与上传

```powershell
# Git 自带 gpg 时需要（Gpg4win/系统 gpg 已在 PATH 则跳过）
$env:Path = "<Git安装目录>\usr\bin;" + $env:Path

# 步骤一：预热 passphrase（首次或缓存超 2 小时必做）。弹密码框由人工输入。
# 原因：maven-gpg-plugin 以 --batch 签名，禁止弹框；未缓存会报 No pinentry 直接失败
"test" | gpg --clearsign --local-user <keyId> --output $env:TEMP\prewarm.asc
# 成功标志：退出码 0 且生成 prewarm.asc；此后 2 小时内 deploy 无需再输密码

# 步骤二：上传。代理参数走环境变量，避免 PowerShell/cmd 对 | 的二次解析
$env:JAVA_TOOL_OPTIONS = "-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 -Dhttp.nonProxyHosts=maven.aliyun.com|*.aliyun.com|localhost|127.0.0.1"
mvn clean deploy -P release "-DskipTests"
# 不需要代理的网络环境：跳过 JAVA_TOOL_OPTIONS 一行
```

- 成功标志：日志出现 `Uploaded bundle successfully ... deploymentId: <uuid>` 与 `has been validated`；记下 deploymentId 供门户核对。
- 报 `gpg: signing failed: No pinentry` = 未预热或缓存过期：重跑步骤一再 deploy。
- **不要**把代理写成 mvn 命令行参数 `-Dhttp.nonProxyHosts=...|...`：cmd 二次解析会把 `|` 当管道符，命令碎裂报错。
- 发布构建建议先在同代码树跑过完整 `mvn verify`；deploy 时可 `-DskipTests` 节省时间。

### 3.6 门户 Publish 与验证

1. 门户 → **View Deployments**：确认本次 deployment 状态 VALIDATED，核对构件清单（31 个）。
2. 点 **Publish**（不可逆）。约 30 分钟后同步到 `repo.maven.apache.org/maven2`；search.maven.org 索引更新需数小时。国内镜像（阿里云等）从中央仓库二次同步，通常再滞后数小时至一天；**镜像 404 不代表发布失败**，以官方仓库目录为准。
3. 验证（任选）：
   - 浏览器打开 `https://repo.maven.apache.org/maven2/io/github/lvpv/scorpio-framework-core/1.0.0/`；
   - 干净环境执行 `mvn dependency:get "-Dartifact=io.github.lvpv:scorpio-framework-core:1.0.0"`。
4. 使用方无需任何仓库配置，直接声明依赖即可；版本仲裁引入 `io.github.lvpv:scorpio-framework-dependencies:1.0.0`（type=pom, scope=import）。

### 3.7 macOS 操作手册

已在 macOS（Apple Silicon / Homebrew）上核对过的路径。Windows 专有步骤仍以 §3.1～§3.5 为准。

**环境**

```bash
brew install gnupg pinentry-mac
gpg --version
```

`~/.gnupg/gpg-agent.conf`：

```
pinentry-program /opt/homebrew/bin/pinentry-mac
default-cache-ttl 7200
max-cache-ttl 28800
```

写完执行 `gpgconf --kill gpg-agent`。shell 里保留 `export GPG_TTY=$(tty)`，pinentry 才能找到当前终端。

**settings.xml**

本机 Maven 安装在 `/Users/lvpb/App/Maven/apache-maven-3.9.12`，全局 `conf/settings.xml` 已指定本地仓库 `/Users/lvpb/Store/MavenRepository`。用户级配置写 `~/.m2/settings.xml` 的 `<servers>`，**id 必须是 `central`**。不要把 Token 写进仓库或全局 Maven 安装目录后提交。若 `~/.m2/settings.xml` 不写 `<localRepository>`，仍走全局仓库路径。

**迁移已有密钥或本机新建**（与 §3.3 相同，命令改 bash）：

```bash
# 方案 A：导入
gpg --import scorpio-secret.asc
gpg --list-secret-keys --keyid-format long
rm -f scorpio-secret.asc

# 方案 B：新建
gpg --quick-gen-key "lvpb <lvpv@users.noreply.github.com>" rsa4096 sign never
gpg --list-secret-keys --keyid-format long
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys <40位指纹>
```

**预热与上传**

```bash
export GPG_TTY=$(tty)
echo test | gpg --clearsign --local-user <keyId> --output /tmp/prewarm.asc

# 需要代理时
export JAVA_TOOL_OPTIONS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 -Dhttp.nonProxyHosts=maven.aliyun.com|*.aliyun.com|localhost|127.0.0.1"
mvn clean deploy -P release -DskipTests
```

成功锚点与 §3.5 / §3.6 相同。下一发版从 `1.0.1` 起，不要重发 `1.0.0`。

## 4. 版本迭代

1. 同步修改三处 `<revision>`：根 `pom.xml`、`scorpio-framework-parent/pom.xml`、`scorpio-framework-dependencies/pom.xml`（flatten 会在 validate 阶段解析 `${revision}`）。
2. 完整 `mvn verify` 通过后，按 §3.5 上传、§3.6 发布。
3. **已发布版本号不可复用**；修复只能递增版本（如 1.0.1）。中央仓库正式通道不接受 SNAPSHOT。
4. 建议发布提交打 git tag（如 `v1.0.1`），保证发布物与源码记录对应。
5. 版本号语义建议：修 bug 递增修订号（1.0.1）；兼容新功能递增次版本号（1.1.0）；破坏性变更递增主版本号（2.0.0）。同步更新 README 的“当前版本”字样。
6. **多机协作纪律**：发版前先 pull；同一版本号只允许一台机器发布一次（已发布版本再 deploy 会校验失败）；不同机器可用不同 GPG 密钥，不影响同一命名空间发布。
7. 发布配置本身的改动（POM/profile/文档）须先 commit 并 push，其他机器 pull 后才具备发布能力。

## 5. 常见问题

| 现象 | 原因与处理 |
|---|---|
| deploy 报 401 | settings.xml 缺 id=central 的 server，或 Token 失效；重新生成 Token 并核对 id |
| 命名空间校验失败 | 登录账号不对（命名空间绑定 GitHub 登录账号）；确认 View Namespaces 中 io.github.lvpv 为 Verified |
| `error running '/usr/lib/gnupg/keyboxd'` | Git 自带 gpg 缺 DLL 搜索路径：会话 PATH 前置 `<Git目录>\usr\bin` |
| `cannot open 'no tty'` | 无终端环境：改在可见终端执行，或配置 gpg-agent.conf 的 pinentry-program 为 pinentry-w32.exe |
| 签名失败 / 验签不通过 | 公钥未上传密钥服务器，或签名密钥与上传公钥不匹配；按 §3.3 核对 |
| `gpg: signing failed: No pinentry` | batch 签名不弹框且 passphrase 未缓存：按 §3.5 步骤一预热后重试 |
| 门户校验 FAILED（缺件） | 某模块缺 sources/javadoc/asc：确认该模块继承 parent 且以 `-P release` 构建；pom  packaging 模块无需 jar 附件 |
| javadoc 构建报错 | profile 已设 doclint none；若仍失败看具体模块注释语法，修复后重跑 |
| 上传超时 | 境外链路问题：按 §3.5 配 JVM 代理，镜像域名留在 nonProxyHosts |

## 6. 自动化边界（供 AI 工具执行参考）

- **可由 AI/脚本直接执行**：环境检查、密钥生成命令（passphrase 输入除外）、公钥上传与检索验证、settings.xml 写入（Token 值由人提供）、三处 revision 修改、`mvn verify` / `mvn deploy -P release`、同步探测与 `dependency:get` 验证。
- **必须由人完成**：门户登录与 Token 生成（浏览器+账号）、pinentry 输入 passphrase、门户点 Publish（不可逆决策）、私钥迁移文件的加密传输。
- **判定锚点**：verify 以 `BUILD SUCCESS` 且测试 0 失败为准；deploy 以 `has been validated` 为准；发布成功以门户构件页 HTTP 200 为准；全球可用以官方仓库目录出现文件且 `dependency:get` 成功为准。

> AI生成
