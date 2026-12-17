package com.lvpb.scorpio.framework.social.constant;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 系统支持的社交平台（有限枚举；yml / 前端 / 绑定表只认这些编码）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public enum SocialPlatform {

    /** 钉钉 */
    DINGTALK("DINGTALK", "钉钉"),

    /** 码云 Gitee */
    GITEE("GITEE", "码云");

    private final String code;
    private final String label;

    SocialPlatform(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * 稳定编码（配置键、绑定表、oauth {@code platform} 参数）。
     *
     * @return 编码
     */
    public @NonNull String code() {
        return code;
    }

    /**
     * 展示名。
     *
     * @return 中文名
     */
    public @NonNull String label() {
        return label;
    }

    /**
     * 解析配置/请求中的平台编码（大小写不敏感）。
     *
     * @param raw 原始串
     * @return 平台枚举
     */
    public static @NonNull SocialPlatform fromCode(@Nullable String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "platform 不能为空");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (SocialPlatform platform : values()) {
            if (platform.code.equals(normalized) || platform.name().equals(normalized)) {
                return platform;
            }
        }
        throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "不支持的社交平台: " + raw);
    }

    /**
     * 尝试解析；非法返回 {@code null}。
     *
     * @param raw 原始串
     * @return 平台或 {@code null}
     */
    @Nullable
    public static SocialPlatform tryFromCode(@Nullable String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return fromCode(raw);
        } catch (BusinessException ex) {
            return null;
        }
    }

    /**
     * 是否为支持的平台编码。
     *
     * @param raw 原始串
     * @return true 支持
     */
    public static boolean supported(@Nullable String raw) {
        return Objects.nonNull(tryFromCode(raw));
    }
}
