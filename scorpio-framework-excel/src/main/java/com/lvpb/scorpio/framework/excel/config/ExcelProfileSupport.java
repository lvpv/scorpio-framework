package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import org.jspecify.annotations.Nullable;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * profile、废弃键、任务运行条件。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelProfileSupport {

    private static final List<String> FORBIDDEN_KEYS = List.of(
            "scorpio.excel.mask-enabled",
            "scorpio.excel.permission-enabled",
            "scorpio.excel.batch-import-enabled",
            "scorpio.excel.simple-mode",
            "scorpio.excel.endpoint-enabled");

    private ExcelProfileSupport() {
    }

    /**
     * 废弃键出现即失败（与 enabled 无关）。
     *
     * @param environment 环境
     */
    public static void rejectLegacyKeys(Environment environment) {
        for (String key : FORBIDDEN_KEYS) {
            if (environment.containsProperty(key)) {
                throw new FrameworkException(ExcelReason.EXCEL_LEGACY_KEY_FORBIDDEN,
                        "禁止配置 " + key + "，请改用 scorpio.excel.profile=sync|task");
            }
        }
    }

    /**
     * 空白视为 sync；其余原样小写。
     *
     * @param profile 配置值
     * @return sync 或调用方写下的小写文本
     */
    public static String normalizeProfile(@Nullable String profile) {
        if (!StringUtils.hasText(profile)) {
            return ExcelConstants.PROFILE_SYNC;
        }
        return profile.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * @param profile 配置值
     * @return 是否 task 档
     */
    public static boolean isTask(@Nullable String profile) {
        return ExcelConstants.PROFILE_TASK.equals(normalizeProfile(profile));
    }

    /**
     * 只接受 sync / task。空白按 sync。
     *
     * @param profile 配置值
     */
    public static void requireKnownProfile(@Nullable String profile) {
        String normalized = normalizeProfile(profile);
        if (!ExcelConstants.PROFILE_SYNC.equals(normalized) && !ExcelConstants.PROFILE_TASK.equals(normalized)) {
            throw new FrameworkException(ExcelReason.EXCEL_PROFILE_INVALID,
                    "scorpio.excel.profile 仅支持 sync|task，当前为 " + profile);
        }
    }

    /**
     * 空白视为 ignore。
     *
     * @param strategy 配置值
     * @return ignore 或 error，或其它小写原文
     */
    public static String normalizeUnknownStrategy(@Nullable String strategy) {
        if (!StringUtils.hasText(strategy)) {
            return ExcelConstants.UNKNOWN_IGNORE;
        }
        return strategy.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 只接受 ignore / error。
     *
     * @param strategy 配置值
     */
    public static void requireKnownUnknownStrategy(@Nullable String strategy) {
        String normalized = normalizeUnknownStrategy(strategy);
        if (!ExcelConstants.UNKNOWN_IGNORE.equals(normalized) && !ExcelConstants.UNKNOWN_ERROR.equals(normalized)) {
            throw new FrameworkException(ExcelReason.EXCEL_CONFIG_INVALID,
                    "scorpio.excel.unknown-column-strategy 仅支持 ignore|error，当前为 " + strategy);
        }
    }

    /**
     * task 档：Store 与可写产物的通道缺一不可，原因码分开。
     *
     * @param store   任务 Store
     * @param channel 文件通道
     */
    public static void requireTaskRuntime(@Nullable ExcelTaskStore store, @Nullable ExcelFileChannel channel) {
        if (Objects.isNull(store)) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_STORE_REQUIRED,
                    "profile=task 需要 ExcelTaskStore。未提供其它实现时会注册 InMemoryExcelTaskStore；当前 Store 缺失");
        }
        if (Objects.isNull(channel) || !channel.supportsTaskArtifacts()) {
            throw new FrameworkException(ExcelReason.EXCEL_FILE_CHANNEL_REQUIRED,
                    "profile=task 需要可读写产物的 ExcelFileChannel。同步占位通道不能承接任务产物");
        }
    }

    /**
     * file 桥在 task 档只接受 library / ops。
     *
     * @param fileProfile scorpio.file.profile
     */
    public static void requireTaskFileProfile(@Nullable String fileProfile) {
        String normalized = Objects.isNull(fileProfile) ? "" : fileProfile.trim().toLowerCase(Locale.ROOT);
        if (!"library".equals(normalized) && !"ops".equals(normalized)) {
            throw new FrameworkException(ExcelReason.EXCEL_FILE_PROFILE_REQUIRED,
                    "excel profile=task 要求 scorpio.file.profile=library|ops，当前为「"
                            + (Objects.isNull(fileProfile) ? "" : fileProfile) + "」");
        }
    }
}
