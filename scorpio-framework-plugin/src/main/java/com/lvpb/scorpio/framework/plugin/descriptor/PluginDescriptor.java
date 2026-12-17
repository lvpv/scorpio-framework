package com.lvpb.scorpio.framework.plugin.descriptor;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * 插件描述。入口包名取 {@code server.basePackage}；未声明时只接受不含连字符的 id，映射为 {@code plugin.&lt;id&gt;}。
 *
 * @param id              插件 ID（[a-z0-9-] 3~64）
 * @param name            展示名
 * @param version         SemVer
 * @param edition         community 或 enterprise
 * @param requiresCore    核心版本范围（AND）
 * @param requiresPlugins 依赖插件
 * @param conflicts       冲突插件
 * @param features        功能码
 * @param runtime         IN_PROCESS 或 PROCESS
 * @param server          服务端声明，含扫描包
 * @param ui              UI 目录
 * @param migrations      迁移位置
 * @param publisher       发布者
 * @param signature       {@code ed25519:<keyId>:<signatureBase64>}
 *
 * @author lvpb
 * @since 2026-12-02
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
     * 创建实例。
     */
    public PluginDescriptor {
        requiresPlugins = copy(requiresPlugins);
        conflicts = copy(conflicts);
        features = copy(features);
    }

    private static List<String> copy(List<String> values) {
        return Objects.isNull(values) || values.isEmpty() ? List.of() : List.copyOf(values);
    }

    /**
     * @param module      模块名（提示）
     * @param basePackage 组件扫描包；id 含连字符时必须声明
     */
    public record Server(@Nullable String module, @Nullable String basePackage) {
    }

    /**
     * @param dir UI 资源目录
     */
    public record Ui(String dir) {
    }

    /**
     * @param location 迁移位置，锚定 {@code db/plugin/{id}/}
     */
    public record Migrations(String location) {
    }
}
