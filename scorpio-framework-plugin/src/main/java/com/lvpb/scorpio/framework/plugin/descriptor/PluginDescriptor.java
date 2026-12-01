package com.lvpb.scorpio.framework.plugin.descriptor;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 插件描述（38 号 Q2——scorpio-plugin.json 的模型面）。
 *
 * <p><b>字段面</b>：id/name/version/edition（community|enterprise）/
 * requiresCore（AND 比较式）/requiresPlugins/conflicts/features（ee. 前缀
 * =企业功能）/runtime（IN_PROCESS|PROCESS——Q5 双模式作者声明+宿主单向
 * 否决权：PROCESS 声明可信插件可降 IN_PROCESS、不可信声明 IN_PROCESS
 * 强升 PROCESS，安全方向单向）/server.module/ui.dir/migrations.location
 * （锚定 db/plugin/{id}/）/publisher/signature（Q4 包签名锚）。</p>
 *
 * <p><b>入口约定</b>（Q2 裁决）：不含 entrypoint——运行时宿主经子上下文
 * componentScan 扫插件 jar 的 Spring 注解锚定插件包路径（描述是身份证
 * 不是启动脚本——纯元数据性质）。</p>
 *
 * @param id              插件 ID（[a-z0-9-] 3~64）
 * @param name            展示名（1~128）
 * @param version         SemVer
 * @param edition         社区/企业
 * @param requiresCore    核心版本范围（AND 比较式）
 * @param requiresPlugins 依赖插件 ID 集
 * @param conflicts       冲突插件 ID 集
 * @param features        功能码集（ee. 前缀=企业）
 * @param runtime         运行模式声明
 * @param server          服务端模块声明
 * @param ui              UI 目录声明
 * @param migrations      迁移位置声明
 * @param publisher       发布者
 * @param signature       包签名（ed25519: 前缀）
 * @author lvpb
 */
public record PluginDescriptor(
        String id,
        String name,
        String version,
        String edition,
        String requiresCore,
        List<String> requiresPlugins,
        List<String> conflicts,
        List<String> features,
        String runtime,
        @Nullable Server server,
        @Nullable Ui ui,
        @Nullable Migrations migrations,
        String publisher,
        @Nullable String signature) {

    /**
     * 服务端模块声明。
     *
     * @param module 模块名（提示性——实际装配走 componentScan）
     */
    public record Server(String module) {
    }

    /**
     * UI 目录声明。
     *
     * @param dir UI 资源目录
     */
    public record Ui(String dir) {
    }

    /**
     * 迁移位置声明（location 锚定 db/plugin/{id}/）。
     *
     * @param location classpath 迁移位置
     */
    public record Migrations(String location) {
    }
}
