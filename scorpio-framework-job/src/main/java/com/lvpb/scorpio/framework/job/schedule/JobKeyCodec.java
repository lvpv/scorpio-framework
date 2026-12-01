package com.lvpb.scorpio.framework.job.schedule;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.job.constant.JobConstants;

/**
 * Quartz JobKey 租户编码器（30 号 Q3——jobGroup="t{tenantId}:{逻辑分组}"）。
 *
 * <p>编码进 group 的收益：所有 Quartz 管理操作天然带租户维度 + group 级 API
 * 免费获得"一键暂停某租户全部任务"（欠费停用联动位）。</p>
 *
 * @author lvpb
 */
public final class JobKeyCodec {

    private JobKeyCodec() {
    }

    /**
     * 编码 group。
     *
     * @param tenantId 租户
     * @param logicGroup 逻辑分组（业务自定，如 "report"）
     * @return "t{tenantId}:{logicGroup}"
     */
    public static String encodeGroup(Long tenantId, String logicGroup) {
        return JobConstants.GROUP_PREFIX + tenantId + JobConstants.GROUP_SEPARATOR + logicGroup;
    }

    /**
     * 解码租户（group 还原 tenantId——对账/回显用）。
     *
     * @param group 编码后的 group
     * @return 租户 ID；非本编码形态 null
     */
    public static Long decodeTenant(String group) {
        if (ObjectUtil.isNull(group) || !group.startsWith(JobConstants.GROUP_PREFIX)) {
            return null;
        }
        int sep = group.indexOf(JobConstants.GROUP_SEPARATOR);
        if (sep <= JobConstants.GROUP_PREFIX.length()) {
            return null;
        }
        try {
            return Long.parseLong(group.substring(JobConstants.GROUP_PREFIX.length(), sep));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
