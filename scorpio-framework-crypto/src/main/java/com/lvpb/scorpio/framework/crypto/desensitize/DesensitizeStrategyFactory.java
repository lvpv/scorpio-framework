package com.lvpb.scorpio.framework.crypto.desensitize;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 脱敏策略工厂（23 号 Q8——注册制收集 + 参数化双类型兼底；Q8-Ext 双通道归一）
 *
 * <p><b>注册制</b>：全部策略（内置八 + 业务自定义）经容器收集、按 {@code type()}
 * 建索引——同码多实现启动即炸（DESENSITIZE_DUPLICATE，确定性红线）。业务同码
 * Bean 覆盖内置行为（可让渡）。</p>
 *
 * <p><b>参数化双类型兼底</b>：CUSTOM（保留前 X 后 Y）与 HIDE_SUFFIX（隐藏后
 * N 位——变长安全从尾部起算）无注册策略时走框架内建参数化掩码；注册同码
 * 策略则覆盖参数化行为（与具名类型同规）。</p>
 *
 * <p><b>双通道归一</b>（Q8-Ext 2026-11-02 用户裁决）：注解静态通道与
 * {@link DesensitizeService} 编程式通道（低代码配置驱动）统一收敛到
 * {@link DesensitizeOption} 参数集——单一掩码路径，语义无分叉。</p>
 *
 * <p><b>失败语义</b>：未知类型/参数非法抛错——序列化器捕获后输出 {@code ***}
 * （fail-mask：脱敏链路任何异常都不裸奔原文）。</p>
 *
 * <p>线程安全：构造后索引不可变，方法无状态可并发调用。</p>
 *
 * @author lvpb
 */
public class DesensitizeStrategyFactory {

    /**
     * 类型码 → 策略索引（构造后不可变）
     */
    private final Map<String, DesensitizeStrategy> strategies;

    /**
     * 构造索引（唯一性 fail-fast 在此发生）。
     *
     * @param collected 容器收集的策略集（可空——序列化器层面全 CUSTOM 参数化兜底）
     */
    public DesensitizeStrategyFactory(@Nullable List<DesensitizeStrategy> collected) {
        Map<String, DesensitizeStrategy> index = new LinkedHashMap<>();
        if (ObjectUtil.isNotNull(collected)) {
            for (DesensitizeStrategy strategy : collected) {
                DesensitizeStrategy previous = index.putIfAbsent(strategy.type(), strategy);
                if (ObjectUtil.isNotNull(previous)) {
                    throw new FrameworkException(CryptoReason.DESENSITIZE_DUPLICATE,
                            "脱敏类型 " + strategy.type() + " 注册了多个实现: "
                                    + previous.getClass().getName() + " / " + strategy.getClass().getName(),
                            null);
                }
            }
        }
        this.strategies = index;
    }

    /**
     * 按注解脱敏（静态通道——适配归一参数集后走核心路径）。
     *
     * @param annotation 脱敏注解（非空）
     * @param value      原始值
     * @return 脱敏后的值
     */
    public String desensitize(Desensitize annotation, String value) {
        return desensitize(DesensitizeOption.from(annotation), value);
    }

    /**
     * 按参数集脱敏（归一核心——编程式门面/低代码配置驱动直入；空白短路 +
     * enabled 开关 + 注册策略 → CUSTOM/HIDE_SUFFIX 参数化兼底 → 未知类型拒）。
     *
     * @param option 脱敏参数集（非空）
     * @param value  原始值
     * @return 脱敏后的值
     */
    public String desensitize(DesensitizeOption option, String value) {
        if (StrUtil.isBlank(value) || !option.enabled()) {
            return value;
        }
        DesensitizeStrategy strategy = strategies.get(option.type());
        if (ObjectUtil.isNotNull(strategy)) {
            return strategy.desensitize(value);
        }
        if (DesensitizeConstants.CUSTOM.equals(option.type())) {
            return customMask(option, value);
        }
        if (DesensitizeConstants.HIDE_SUFFIX.equals(option.type())) {
            return hideSuffixMask(option, value);
        }
        throw new IllegalStateException("脱敏策略未注册: " + option.type());
    }

    /**
     * 已注册类型数（启动自知日志用）。
     *
     * @return 类型数
     */
    public int registeredCount() {
        return strategies.size();
    }

    /**
     * CUSTOM 参数化掩码（保留前 X 后 Y；保留和 >= 全长原样）。
     * @param option 参数集
     * @param value 原值
     * @return 掩码值
     */
    private String customMask(DesensitizeOption option, String value) {
        int prefixKeep = option.prefixKeep();
        int suffixKeep = option.suffixKeep();
        int length = value.length();
        if (prefixKeep + suffixKeep >= length) {
            return value;
        }
        String prefix = prefixKeep > 0 ? StrUtil.subPre(value, prefixKeep) : StrUtil.EMPTY;
        String suffix = suffixKeep > 0 ? StrUtil.subSuf(value, length - suffixKeep) : StrUtil.EMPTY;
        String masked = StrUtil.repeat(option.replaceChar(), length - prefixKeep - suffixKeep);
        return prefix + masked + suffix;
    }

    /**
     * HIDE_SUFFIX 参数化掩码（从尾部隐藏 N 位——变长安全；不足全掩；未配位数拒绝）。
     * @param option 参数集
     * @param value 原值
     * @return 掩码值
     */
    private String hideSuffixMask(DesensitizeOption option, String value) {
        int hideLast = option.hideLast();
        if (hideLast <= 0) {
            // 意图明确要脱敏却未配位数——拒绝静默原样（序列化层 fail-mask 输出 ***）
            throw new IllegalStateException("HIDE_SUFFIX 需隐藏位数 hideLast > 0");
        }
        int length = value.length();
        if (hideLast >= length) {
            // 值长不足隐藏位数——全掩（保守：短值无可展示前缀，裸奔不如全掩）
            return StrUtil.repeat(option.replaceChar(), length);
        }
        return StrUtil.hide(value, length - hideLast, length);
    }
}
