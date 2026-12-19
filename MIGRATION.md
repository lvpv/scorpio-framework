# Scorpio Framework 发布迁移与异机接管指南

> 读者：持有**发布前旧基线**（`cab9326` 及以前，groupId 仍为 `com.lvpb.scorpio`）的机器上的开发者或 AI 智能体。
> 目标读者状态：本地仓库落后于 GitHub `main`；可能带有本地增量修改；尚未配置任何发布凭据。
> 配套文档：[PUBLISHING.md](./PUBLISHING.md)（发布操作手册）、[CONVENTIONS.md](./CONVENTIONS.md)（工程规范）。
> 安全约定：本仓库在 GitHub **公开**。本文档与任何提交中**不得出现**门户 Token、GPG passphrase、私钥内容；敏感值仅经加密渠道或人工传递。

## 1. 我们要做什么

背景：主机器已于 2026-12-18 完成中央仓库发布改造，并以 `io.github.lvpv` 坐标首发 **1.0.0（已 PUBLISHED，永久固化）**。本机器仓库仍停在发布前基线，直接在其上开发或发布会产生坐标错配与配置缺失。

本指南要达成四件事：

1. **同步**：把本地仓库安全更新到 GitHub `main` 最新（保留本地增量，不丢工作）；
2. **迁移**：把本地增量（新模块、下游业务工程引用）对齐到新坐标 `io.github.lvpv`；
3. **配置**：完成一次性发布配置（门户 Token、GPG、settings.xml、代理、passphrase 缓存）；
4. **发布**：具备独立发版能力，按统一流程上传并由人工 Publish。

明确不做：不改 Java 根包名（`com.lvpb.scorpio.framework.*` 保持不变）；不改业务代码逻辑；不重发 1.0.0；不引入新的运行时依赖。

## 2. 做了什么（主机器变更清单）

| 提交 | 内容 |
|---|---|
| `70d4c5e` | 发布改造：31 个 POM 坐标迁移；3 个顶层 POM 元数据 + release profile；新增 LICENSE、PUBLISHING.md；CONVENTIONS/README 同步（35 文件） |
| `9f290e9` | PUBLISHING.md 修订：异机前置、GPG 预热、代理命令修正、自动化边界 |
| 本文档提交 | 新增 MIGRATION.md 及交叉链接 |

变更明细：

- **坐标迁移**：31 个 `pom.xml` 中所有 `<groupId>com.lvpb.scorpio</groupId>` → `<groupId>io.github.lvpv</groupId>`（含模块 parent 引用、模块间依赖、BOM 登记）。**仅 Maven 坐标，Java 包名零改动**。
- **发布元数据**：根 `pom.xml`、`scorpio-framework-parent/pom.xml`、`scorpio-framework-dependencies/pom.xml` 补 `url`/`licenses`(Apache-2.0)/`developers`/`scm`；28 个能力模块经 parent 继承获得。
- **release profile**（上述三个顶层 POM 各一份，模块继承生效）：

  | 插件 | 版本 | 作用 |
  |---|---|---|
  | maven-source-plugin | 3.3.1 | 产出 -sources.jar |
  | maven-javadoc-plugin | 3.11.2 | 产出 -javadoc.jar（doclint none、UTF-8） |
  | maven-gpg-plugin | 3.2.7 | verify 阶段签名 |
  | central-publishing-maven-plugin | 0.8.0 | 上传中央门户（autoPublish=false、waitUntil=validated） |

- **LICENSE**：Apache-2.0 全文；**文档**：PUBLISHING.md、MIGRATION.md。
- **澄清"增加了很多依赖"**：运行时依赖与 BOM **没有任何新增**；新增的只是发布期插件与元数据。业务代码、测试、CI（`.github/workflows/verify.yml`）均不受影响。

验证记录：release 干跑 31/31 模块成功（sources/javadoc 齐备）；完整 `mvn clean verify` 31/31、455 测试全绿；1.0.0 已上传 VALIDATED 并 Publish 成功。

## 3. 为什么这么做

| 决策 | 理由 |
|---|---|
| groupId 改 `io.github.lvpv` | 中央仓库强制命名空间验证：自有域名（DNS TXT）或 `io.github.<GitHub用户名>`。`com.lvpb.scorpio` 需拥有 lvpb.com 域名，不具备；GitHub 账号 lvpv 登录门户即自动验证 `io.github.lvpv` |
| Java 包名不动 | Maven 坐标与 Java 包名无绑定关系；改包名会波及全部源码与使用方 import，收益为零 |
| Apache-2.0 | 含专利授权条款，Spring 生态主流，对企业使用友好；中央仓库要求声明许可证 |
| 发布配置放 `release` profile | 日常 `mvn verify` 与 CI 不需要 GPG/签名/上传，保持零干扰；发布显式 `-P release` 触发 |
| `autoPublish=false` + `waitUntil=validated` | 上传与公开分离：机器只做到校验通过，**不可逆的 Publish 留给人工决策** |
| 三处 `<revision>` + flatten | 多模块统一版本的 CI-friendly 写法；flatten 在 validate 阶段把 `${revision}` 解析进发布 POM |
| 不处理 spring-boot repackage | Boot 4.x starter-parent 已把 spring-boot-maven-plugin 放入 pluginManagement，本仓模块未声明它，产出的本就是普通库 jar |
| javadoc `doclint none` | JDK 21 javadoc 校验极严，发布只要求 jar 存在且可生成；注释规范仍由 CONVENTIONS 约束 |
| 统一版本整体发布 | 即使只改一个模块也全仓升版本，保证 BOM 仲裁不出现版本错配 |

## 4. 注意事项

**红线（违反即事故）：**

1. 已 Publish 的版本号**永久不可改删、不可复用**；任何修复发新版本（1.0.1 起）。
2. 中央仓库正式通道**不接受 SNAPSHOT**。
3. 同一版本号**只允许一台机器发布一次**；发版前先 pull。
4. Publish 不可逆；点前在门户核对 31 个构件清单。
5. 公开仓库中**禁止提交任何敏感值**（Token、passphrase、私钥、含敏感值的截图）；passphrase 不经聊天明文传递。

**环境坑（均已实测，处理见 PUBLISHING.md §5）：**

| 坑 | 处理 |
|---|---|
| Maven GPG 插件 `--batch` 签名不弹密码框，未缓存报 `No pinentry` | deploy 前预热：`"test" \| gpg --clearsign --local-user <keyId> --output $env:TEMP\prewarm.asc`（人工输密码），缓存 2 小时内有效 |
| Git 自带 gpg 报 keyboxd 错误 | 会话 PATH 前置 `<Git目录>\usr\bin` |
| 无终端报 `cannot open 'no tty'` | 可见终端执行，或 gpg-agent.conf 配 pinentry-w32.exe 后 kill agent |
| PowerShell 下 mvn 命令行 `-Dhttp.nonProxyHosts=...\|...` 被 cmd 拆碎 | 代理参数改走 `$env:JAVA_TOOL_OPTIONS`（见 §6.2） |
| 阿里云镜像 404 | 镜像二次同步滞后数小时至一天，不代表发布失败；以官方仓库目录为准 |
| keyserver 搜索查不到刚上传的公钥 | 索引延迟；按指纹直查 `pks/lookup?op=get&search=0x<keyId>` 为准 |
| 发布后 staging 状态 API 返回 500 | 记录已迁出 staging，属已发布特征；以门户构件页/Deployments 页为准 |
| IDEA 报发布插件 not found | 插件尚未下载：Reload Maven Project，或 `mvn dependency:get "-Dartifact=org.apache.maven.plugins:maven-gpg-plugin:3.2.7"` |

## 5. 那台电脑如何一步一步更新与迁移

下列 PowerShell 命令给 Windows 主机器用。macOS 把同样的 git 步骤改成 bash 即可，无需另写一套流程。本机若已经 `main` 对齐 `origin/main` 且含 `70d4c5e` / `9f290e9` / MIGRATION 提交，跳过 Step 0～2，直接做 Step 3c（下游坐标）和 §6（发布环境）。

### Step 0 备份（先做，防丢工作）

```powershell
cd <本地仓库目录>
git branch backup/pre-migration          # 本地备份分支
git bundle create ../scorpio-pre-migration.bundle --all   # 仓库外整仓备份
git log --oneline -5                     # 记录本地 HEAD
git status --short                       # 记录未提交改动
```

macOS：

```bash
cd <本地仓库目录>
git branch backup/pre-migration
git bundle create ../scorpio-pre-migration.bundle --all
git log --oneline -5
git status --short
```

### Step 1 取远程并检查分叉

```powershell
git fetch origin
git log --oneline main..origin/main      # 远程有、本地没有（应含 70d4c5e、9f290e9 等）
git log --oneline origin/main..main      # 本地有、远程没有（本地增量提交）
```

macOS 同样执行上述三条 git 命令。

按下表选择合并方式：

| 本地状态 | 操作 |
|---|---|
| 无本地提交、无未提交改动 | `git merge origin/main`（快进） |
| 有未提交改动 | 先 `git stash push -m pre-migration`（或提交到临时分支），合并后 `git stash pop` 处理冲突 |
| 有本地增量提交 | `git rebase origin/main`（线性）或 `git merge origin/main`（保留分叉）；逐冲突处理 |

### Step 2 冲突处理原则

- `pom.xml` 冲突：**坐标/parent/release profile/元数据块取远程版本**；本地新增的模块声明、依赖、功能性配置保留并手工合入。
- 源码冲突：保留本地功能意图，适配新坐标（见 Step 3）。
- 合并后 `git status` 应无 unmerged 路径。

### Step 3 本地增量迁移到新坐标

**3a 残留旧坐标清理**（本仓内本地新增模块/引用）：

```powershell
# 检查
Get-ChildItem -Recurse -Filter pom.xml | Select-String -Pattern 'com\.lvpb\.scorpio'
# 仅替换 groupId 标签（UTF-8 无 BOM 写回），不碰 Java 包名
$enc = New-Object System.Text.UTF8Encoding($false)
Get-ChildItem -Recurse -Filter pom.xml | ForEach-Object {
  $t = [IO.File]::ReadAllText($_.FullName)
  if ($t.Contains('<groupId>com.lvpb.scorpio</groupId>')) {
    [IO.File]::WriteAllText($_.FullName, $t.Replace('<groupId>com.lvpb.scorpio</groupId>', '<groupId>io.github.lvpv</groupId>'), $enc)
  }
}
```

**3b 本地新增模块 checklist**（对照 CONVENTIONS）：parent 指向 `io.github.lvpv:scorpio-framework-parent:${revision}`；在根 pom `<modules>` 与 BOM `<dependencyManagement>` 登记；自带 `name`/`description`；lombok 显式 provided；不声明 test 依赖（父 POM 已注入）。

**3c 下游业务工程改坐标**（若该机器另有引用本框架的业务项目）：

只改**框架构件**的 groupId。下游工程自己的 groupId（例如身份示例、平台仓的 `com.lvpb.scorpio`）保持不动。不要对业务仓执行「全文替换所有 `<groupId>com.lvpb.scorpio</groupId>`」。

```xml
<!-- 旧：框架依赖 / BOM -->
<groupId>com.lvpb.scorpio</groupId>
<artifactId>scorpio-framework-dependencies</artifactId>
<!-- 新 -->
<groupId>io.github.lvpv</groupId>
<artifactId>scorpio-framework-dependencies</artifactId>
```

依赖版本改 `1.0.0`，从 Maven Central 直接拉取。只有改框架源码、尚未发新版本时，才用本仓 `mvn -DskipTests install` 过渡。推荐引 BOM 仲裁：

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.github.lvpv</groupId>
      <artifactId>scorpio-framework-dependencies</artifactId>
      <version>1.0.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

本地仓库中旧的 `com/lvpb/scorpio` 安装产物可留可删，不影响新坐标。

### Step 4 自检与收尾

```powershell
Get-ChildItem -Recurse -Filter pom.xml | Select-String -Pattern 'com\.lvpb\.scorpio'   # 必须 0 命中
mvn clean verify                                                                      # 31/31 且测试 0 失败
git add -A; git commit -m "chore: 本地增量迁移至 io.github.lvpv 坐标"
git push origin main                                                                  # 增量回传，避免两机分叉
```

## 6. 发布配置（一次性）与可移植参数

### 6.1 配置步骤摘要

1. **Token**：GitHub lvpv 登录 central.sonatype.com → View Account → Generate User Token → 写入 settings.xml（§6.2 模板）。命名空间免验证（账号绑定）。
2. **GPG**：Windows 无程序先装（`winget install GnuPG.Gpg4win` 或 Git 自带）；macOS 用 `brew install gnupg pinentry-mac`。**无密钥属正常**，推荐本机新建：

   ```powershell
   gpg --quick-gen-key "lvpb <lvpv@users.noreply.github.com>" rsa4096 sign never
   gpg --list-secret-keys --keyid-format long
   gpg --keyserver hkps://keyserver.ubuntu.com --send-keys <40位指纹>
   ```

3. **gpg-agent.conf**（`~/.gnupg/gpg-agent.conf`）：

   Windows，且使用 Git 自带 gpg 时：

   ```
   pinentry-program D:/Git/git/Git/usr/bin/pinentry-w32.exe
   default-cache-ttl 7200
   max-cache-ttl 28800
   ```

   macOS（Homebrew）：

   ```
   pinentry-program /opt/homebrew/bin/pinentry-mac
   default-cache-ttl 7200
   max-cache-ttl 28800
   ```

   写完 `gpgconf --kill gpg-agent`。路径按本机安装位置改。详细 macOS 步骤见 PUBLISHING.md §3.7。
4. **代理**：按本机网络决定；需要时用 §6.2 的 JAVA_TOOL_OPTIONS。
5. 详细版见 PUBLISHING.md §3。

### 6.2 可移植配置参数总表

**A 类·直接抄（非敏感、与机器无关）：**

| 参数 | 值 |
|---|---|
| 远程仓库 | `https://github.com/lvpv/scorpio-framework.git`，分支 `main` |
| 新 groupId / 旧 groupId | `io.github.lvpv` / `com.lvpb.scorpio`（仅 Maven 坐标） |
| Java 根包（不变） | `com.lvpb.scorpio.framework.{module}` |
| 命名空间 | `io.github.lvpv`（账号 lvpv 下已 Verified） |
| 已固化版本 | `1.0.0`（不可复用）；下次发版建议 `1.0.1` |
| 三处 revision 位置 | 根 pom、scorpio-framework-parent/pom、scorpio-framework-dependencies/pom |
| 发布插件版本 | source 3.3.1 / javadoc 3.11.2 / gpg 3.2.7 / central-publishing 0.8.0 / flatten 1.8.0 |
| settings server id | `central`（必须与 publishingServerId 一致） |
| 阿里云镜像块 | `<mirror><id>aliyunmaven</id><url>https://maven.aliyun.com/repository/public</url><mirrorOf>central</mirrorOf></mirror>` |
| 主机器 GPG 身份 | keyId `B5D4CEBD80BC8415`；指纹 `054BECBE0E5770DF869CF129B5D4CEBD80BC8415`；UID `lvpb <lvpv@users.noreply.github.com>`；rsa4096/sign/never |
| 密钥服务器 | `hkps://keyserver.ubuntu.com`；直查 `https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x<keyId>` |
| 代理参数（需要代理的网络才用） | `$env:JAVA_TOOL_OPTIONS = "-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 -Dhttp.nonProxyHosts=maven.aliyun.com|*.aliyun.com|localhost|127.0.0.1"`（端口按本机代理改） |
| gpg-agent 缓存 | `default-cache-ttl 7200` / `max-cache-ttl 28800` |
| 预热命令 | `"test" \| gpg --clearsign --local-user <keyId> --output $env:TEMP\prewarm.asc` |
| 上传命令 | `mvn clean deploy -P release "-DskipTests"`（先预热、先 verify） |
| 成功锚点 | verify=`BUILD SUCCESS` 且 0 失败；deploy=`has been validated`+deploymentId；发布=门户构件页 200；全球可用=官方仓库目录有文件且 dependency:get 成功 |
| 验证 URL | `https://repo.maven.apache.org/maven2/io/github/lvpv/`；`https://central.sonatype.com/artifact/io.github.lvpv/scorpio-framework-core/1.0.0`；门户 `https://central.sonatype.com/publishing/deployments` |

**B 类·改路径后抄（机器相关）：**

| 参数 | 主机器示例 | 异机处理 |
|---|---|---|
| Maven 安装/conf | `D:\Maven\apache-maven-3.9.10` | 换本机路径；settings 也可放 `~/.m2/settings.xml` |
| 本地仓库 | `E:\MavenRepository` | 可不配（默认 `~/.m2/repository`） |
| JDK | 21（`D:\Java\java`） | 本机 JDK 21+ 即可 |
| Git usr\bin | `D:\Git\git\Git\usr\bin` | 换本机 Git 路径（PATH 前置 + pinentry 行） |

**C 类·敏感，禁止抄进仓库/文档/聊天明文：**

| 项 | 传递方式 |
|---|---|
| 门户 Token | 推荐异机**重新生成**一对（账号级，多机可各持一对）；若复用主机器 Token，仅经加密渠道传递 |
| GPG 私钥 | 可选迁移：主机器 `gpg --export-secret-keys --armor B5D4CEBD80BC8415 > scorpio-secret.asc`，加密渠道传输，异机 `gpg --import` 后**立即删除中转文件**；不迁移则本机新建密钥（完全等效） |
| passphrase | 仅人工记忆/密码管理器；pinentry 弹窗人工输入 |

settings.xml server 模板（值由人填入）：

```xml
<server>
  <id>central</id>
  <username>门户Token的username</username>
  <password>门户Token的password</password>
</server>
```

## 7. 发布执行（配置完成后，每次发版）

1. pull 最新 → 改代码 → 三处 `<revision>` 升版本（如 1.0.1）→ 更新 README 版本字样；
2. `mvn clean verify` 全绿；
3. commit + tag（`v1.0.1`）+ push；
4. 预热 passphrase（距上次签名超 2 小时必做）；
5. 设 PATH/代理环境变量 → `mvn clean deploy -P release "-DskipTests"` → 记录 deploymentId；
6. 门户 Deployments 核对 31 构件 → **人工点 Publish**；
7. 约 30 分钟同步官方仓库 → 验证 URL/dependency:get → 通知使用方升版本。

## 8. 接管验收清单（智能体自检用）

- [ ] `git log` 含 `70d4c5e`、`9f290e9` 与 MIGRATION 提交；`main` 与 `origin/main` 同步
- [ ] 全仓 pom  grep `com.lvpb.scorpio` 0 命中
- [ ] `mvn clean verify` 31/31、测试 0 失败
- [ ] settings.xml 存在 id=central 的 server 且值非空（值不在日志/回复中复述）
- [ ] `gpg --list-secret-keys` 有密钥；公钥按指纹直查 200
- [ ] gpg-agent.conf 缓存 TTL 已配；预热签名退出码 0
- [ ] 发版时 deploy 日志出现 `has been validated`
- [ ] 未在任何提交/文档/聊天中出现 Token、passphrase、私钥明文

> AI生成
