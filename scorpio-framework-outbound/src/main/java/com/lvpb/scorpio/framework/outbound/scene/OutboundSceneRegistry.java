package com.lvpb.scorpio.framework.outbound.scene;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 出站场景注册表（内置枚举 + 业务 SPI）。
 *
 * <p>业务实现若 {@code allowPrivateByPlatformRule=true} 启动失败。
 * 私网上限只属于内置 {@link OutboundScene#JOB_RPC} 与 {@link OutboundScene#FLOW_API}。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class OutboundSceneRegistry {

    private final Map<String, OutboundSceneDefinition> definitions = new LinkedHashMap<>();

    /**
     * 构造并合并。
     *
     * @param businessDefinitions 业务 SPI（可空）
     */
    public OutboundSceneRegistry(List<OutboundSceneDefinition> businessDefinitions) {
        for (OutboundScene builtin : OutboundScene.values()) {
            definitions.put(builtin.scene(), builtin);
        }
        if ((Objects.nonNull(businessDefinitions) && !businessDefinitions.isEmpty())) {
            for (OutboundSceneDefinition definition : businessDefinitions) {
                if (Objects.isNull(definition) || (!StringUtils.hasText(definition.scene()))) {
                    throw new FrameworkException(OutboundReason.OUTBOUND_SCENE_UNKNOWN);
                }
                if (definition.allowPrivateByPlatformRule()) {
                    throw new FrameworkException(OutboundReason.OUTBOUND_SCENE_PRIVATE_CAP,
                            "业务场景不得声明私网上限（仅内置 JOB_RPC/FLOW_API）: " + definition.scene());
                }
                OutboundSceneDefinition previous = definitions.putIfAbsent(definition.scene(), definition);
                if (Objects.nonNull(previous)) {
                    throw new FrameworkException(OutboundReason.OUTBOUND_SCENE_DUPLICATE,
                            "出站场景码冲突: " + definition.scene());
                }
            }
        }
        log.info("[scorpio][outbound] 场景注册完成（内置 {} + 业务扩展 {}）",
                OutboundScene.values().length,
                Objects.isNull(businessDefinitions) ? 0 : businessDefinitions.size());
    }

    /**
     * 按场景码取定义。
     *
     * @param scene 场景码
     * @return 定义；未注册为 null
     */
    public @Nullable OutboundSceneDefinition definitionOf(@Nullable String scene) {
        return Objects.isNull(scene) ? null : definitions.get(scene);
    }

    /**
     * 场景必须已注册。
     *
     * @param scene 场景码
     */
    public void assertRegistered(String scene) {
        if (Objects.isNull(definitions.get(scene))) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SCENE_UNKNOWN);
        }
    }
}
