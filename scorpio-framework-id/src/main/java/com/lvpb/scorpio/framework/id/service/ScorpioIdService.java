package com.lvpb.scorpio.framework.id.service;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.id.config.ScorpioIdProperties;
import com.lvpb.scorpio.framework.id.exception.IdReason;
import com.lvpb.scorpio.framework.id.segment.SequenceFormatter;
import lombok.extern.slf4j.Slf4j;
import com.lvpb.scorpio.framework.id.segment.DynamicSegmentRegistry;
import me.ahoo.cosid.runtime.CosIdRuntime;
import org.jspecify.annotations.Nullable;

/**
 * ID 门面（37 号修订版——业务唯一依赖面，对冲层）。
 *
 * <p><b>对冲语义</b>：业务代码<b>永不直接触 {@code me.ahoo.cosid.*}</b>
 * ——若未来必须替换引擎（CosId 停维护/许可证变更/严重缺陷），替换面 =
 * 本类内部实现，业务零改动。80 行自有 API 换取核心依赖的可替换性。</p>
 *
 * <p><b>四方法</b>：nextId（雪花主键——默认 generator）/ nextFormatted
 * （业务单号——动态号段+格式化）/ nextBatch（批量主键）/ nextPeriodic
 * （周期单号——月度/日报编号）。S-Degrade：引擎缺席时 nextId 走进程内
 * 纯雪花兜底（单实例安全+WARN——与 websocket 认证器缺席同族）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ScorpioIdService {

    private final ScorpioIdProperties properties;
    private final @Nullable CosIdRuntime runtime;
    private final @Nullable DynamicSegmentRegistry dynamicRegistry;

    /**
     * 进程内纯雪花兜底（S-Degrade——引擎缺席时的单实例安全形态；
     * 不依赖 mybatis，workerId 进程随机）
     */
    private final ProcessLocalSnowflake fallbackSequence = new ProcessLocalSnowflake();

    /**
     * 构造注入。
     *
     * @param properties       配置面
     * @param runtime          CosId 运行时（可空——缺席走兜底档）
     * @param dynamicRegistry  动态号段注册表（可空——缺席时 nextFormatted 报错）
     */
    public ScorpioIdService(ScorpioIdProperties properties,
                            @Nullable CosIdRuntime runtime,
                            @Nullable DynamicSegmentRegistry dynamicRegistry) {
        this.properties = properties;
        this.runtime = runtime;
        this.dynamicRegistry = dynamicRegistry;
        if (ObjectUtil.isNull(runtime)) {
            log.warn("[scorpio][id] CosId 运行时缺席——nextId 走进程内纯雪花兜底"
                    + "（单实例安全；多实例部署请配置 cosid.* 启用引擎）");
        }
    }

    /**
     * 下一个全局唯一 ID（雪花主键——默认 generator；引擎缺席走兜底）。
     *
     * @return 63 位雪花 ID
     */
    public long nextId() {
        requireEnabled();
        if (ObjectUtil.isNotNull(runtime)) {
            try {
                return runtime.generator("default").generate();
            } catch (Exception e) {
                // 引擎在场但 default generator 未配置（cosid.generators.default 缺失——
                // 如测试上下文/未完成配置的项目）——降级进程内兜底而非炸调用方
                // （MP 桥接管的 ASSIGN_ID 是全局行为，未配置项目的主键插入不能被劫持到坏路径）
                log.warn("[scorpio][id] CosId default generator 不可达（{}）——本次降级进程内雪花",
                        e.getMessage());
                return fallbackSequence.nextId();
            }
        }
        return fallbackSequence.nextId();
    }

    /**
     * 批量主键（一次取 count 个——Snowflake 逐个生成，接口语义统一）。
     *
     * @param count 数量（>0）
     * @return ID 列表
     */
    public java.util.List<Long> nextBatch(int count) {
        requireEnabled();
        if (count <= 0) {
            throw new IllegalArgumentException("count 必须 > 0");
        }
        java.util.List<Long> ids = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(nextId());
        }
        return ids;
    }

    /**
     * 下一个业务单号（动态号段+格式化——租户隔离在 key 层）。
     *
     * <p>格式：{@code prefix + 周期段 + 补零序号}（如 SN-20261114-000123）。
     * bizKey 动态懒注册（37 号修订版实证通道——运行期直接构造 generator）。</p>
     *
     * @param tenantId 租户（隔离维度）
     * @param bizKey   业务键（表单流水号字段标识——运行期动态）
     * @param prefix   前缀（空串=无前缀）
     * @param sequenceLength 序号补零位数（0=用缺省 6）
     * @return 格式化单号
     */
    public String nextFormatted(Long tenantId, String bizKey, String prefix, int sequenceLength) {
        requireEnabled();
        requireDynamicRegistry();
        long value = dynamicRegistry.next(tenantId, bizKey);
        int length = sequenceLength > 0 ? sequenceLength : properties.getDefaultSequenceLength();
        return SequenceFormatter.format(prefix, value, length);
    }

    /**
     * 下一个周期单号（周期重置——月度/日报编号；周期键按 Asia/Shanghai）。
     *
     * @param tenantId 租户
     * @param bizKey   业务键
     * @param prefix   前缀
     * @param period   周期（DAY/MONTH/YEAR）
     * @param sequenceLength 序号位数
     * @return 格式化周期单号（如 R202611-000001）
     */
    public String nextPeriodic(Long tenantId, String bizKey, String prefix,
                               me.ahoo.cosid.segment.Period period, int sequenceLength) {
        requireEnabled();
        requireDynamicRegistry();
        me.ahoo.cosid.GroupedId grouped = dynamicRegistry.nextPeriodic(
                tenantId, bizKey, period);
        int length = sequenceLength > 0 ? sequenceLength : properties.getDefaultSequenceLength();
        return SequenceFormatter.formatPeriodic(prefix, grouped.period(), grouped.value(), length);
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new FrameworkException(IdReason.ID_NOT_ENABLED);
        }
    }

    private void requireDynamicRegistry() {
        if (ObjectUtil.isNull(dynamicRegistry)) {
            throw new FrameworkException(IdReason.ID_ENGINE_UNAVAILABLE,
                    "动态号段需 CosId 引擎与 JDBC store——请配置 cosid.stores.* 后重启");
        }
    }
}
