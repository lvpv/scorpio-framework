package com.lvpb.scorpio.framework.outbound.scene;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 出站场景注册表（29 号 Q4——枚举 + SPI Bean 装配期合并）。
 *
 * <p>启动收集全部 {@link OutboundSceneDefinition} Bean（枚举经枚举类反射并入）；
 * 重复场景码 fail-fast（与白名单 Store 数据交叉校验的校验方）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OutboundSceneRegistry {

    private final Map<String, OutboundSceneDefinition> definitions = new LinkedHashMap<>();

    /**
     * 构造并合并（装配期一次性——运行只读）。
     *
     * @param businessDefinitions 业务 SPI Bean 清单（可为空——仅内置六场景）
     */
    public OutboundSceneRegistry(List<OutboundSceneDefinition> businessDefinitions) {
        for (OutboundScene builtin : OutboundScene.values()) {
            definitions.put(builtin.scene(), builtin);
        }
        if (ObjectUtil.isNotEmpty(businessDefinitions)) {
            for (OutboundSceneDefinition definition : businessDefinitions) {
                OutboundSceneDefinition previous = definitions.putIfAbsent(definition.scene(), definition);
                if (ObjectUtil.isNotNull(previous)) {
                    throw new IllegalStateException("出站场景码冲突（注册表 fail-fast）: "
                            + definition.scene() + " -> " + definition.getClass().getName()
                            + " vs " + previous.getClass().getName());
                }
            }
        }
        log.info("[scorpio][outbound] 场景注册完成（内置 {} + 业务扩展 {}）",
                OutboundScene.values().length,
                ObjectUtil.isNull(businessDefinitions) ? 0
                        : businessDefinitions.size());
    }

    /**
     * 场景码查定义。
     *
     * @param scene 场景码
     * @return 定义；null 未注册（调用方按 OUTBOUND_SCENE_UNKNOWN 拒）
     */
    public @Nullable OutboundSceneDefinition definitionOf(@Nullable String scene) {
        return ObjectUtil.isNull(scene) ? null : definitions.get(scene);
    }

    /**
     * 场景注册断言（白名单 Store 数据交叉校验——行引用未注册场景 fail-fast）。
     *
     * @param scene 场景码
     * @throws BusinessException OUTBOUND_SCENE_UNKNOWN
     */
    public void assertRegistered(String scene) {
        if (ObjectUtil.isNull(definitions.get(scene))) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
    }
}
