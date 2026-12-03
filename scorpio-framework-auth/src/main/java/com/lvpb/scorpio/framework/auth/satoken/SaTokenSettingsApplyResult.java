package com.lvpb.scorpio.framework.auth.satoken;

import com.lvpb.scorpio.framework.auth.spi.satoken.SaTokenSettings;
import java.util.List;

/**
 * 应用/查询结果。
 *
 * @param effective       当前 Sa-Token 内存生效值
 * @param restartRequired 库中的重启项与内存不一致
 * @param restartFields   待重启字段名
 * @author lvpb
 * @since 2026-12-03
 */
public record SaTokenSettingsApplyResult(
        SaTokenSettings effective,
        boolean restartRequired,
        List<String> restartFields) {
}
