package com.lvpb.scorpio.framework.policy.model;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

/**
 * 策略三态（26 号 Q2——替代布尔，forge NULL 惯例免疫）
 *
 * <p>DB 只存覆盖行——零行=全继承代码默认；行存在但某字段 INHERIT=该字段继承上层。
 * 字段级合并（非整行覆盖）——修 forge 缓存策略"改一个 TTL 必须全填 8 字段"坑。</p>
 *
 * @author lvpb
 */
public enum PolicyState {

    /**
     * 继承上层（默认值——零行或行内字段 IS 0）
     */
    INHERIT(0),

    /**
     * 启用（覆盖默认——该维度强制开启）
     */
    ENABLE(1),

    /**
     * 关闭（覆盖默认——该维度强制关闭）
     */
    DISABLE(2);

    private final int code;

    PolicyState(int code) {
        this.code = code;
    }

    /**
     * 数字编码（DB 存储值）。
     *
     * @return 编码
     */
    public int code() {
        return code;
    }

    /**
     * 解析编码（null/未知→INHERIT——fail-safe 继承默认）。
     *
     * @param code 编码（可 null）
     * @return 三态枚举
     */
    public static PolicyState fromCode(@Nullable Integer code) {
        if (ObjectUtil.isNull(code)) {
            return INHERIT;
        }
        for (PolicyState state : values()) {
            if (state.code == code) {
                return state;
            }
        }
        return INHERIT;
    }
}
