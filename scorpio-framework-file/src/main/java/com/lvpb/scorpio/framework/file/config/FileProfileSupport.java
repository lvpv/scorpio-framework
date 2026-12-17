package com.lvpb.scorpio.framework.file.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * profile / domain / 旧键校验（契约 24）。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public final class FileProfileSupport {

    private static final Pattern DOMAIN = Pattern.compile("^https?://[^/\\s]+$", Pattern.CASE_INSENSITIVE);

    private FileProfileSupport() {
    }

    /**
     * 拒绝已废除配置键。
     *
     * @param env 环境
     */
    public static void rejectLegacyKeys(Environment env) {
        if (env.containsProperty("scorpio.file.simple-mode")
                || env.containsProperty("scorpio.file.endpoint-enabled")) {
            throw new FrameworkException(FileReason.FILE_LEGACY_KEY_FORBIDDEN);
        }
    }

    /**
     * 解析并回写有效 profile。
     *
     * @param properties 配置
     * @param hasLedgerStores 是否存在任一台账 Store Bean
     * @return 有效 profile
     */
    public static String resolveAndApply(ScorpioFileProperties properties, boolean hasLedgerStores) {
        String written = properties.normalizedProfile();
        if (!written.isEmpty()) {
            validateKnown(written);
            if (properties.isPathLike() && hasLedgerStores) {
                throw new FrameworkException(FileReason.FILE_PROFILE_MISCONFIGURED);
            }
            if (properties.isPathLike() && properties.isGovernance()) {
                throw new FrameworkException(FileReason.FILE_PROFILE_MISCONFIGURED);
            }
            if (properties.isPathLike()) {
                validateDomain(properties.resolvedDomain());
                if (ScorpioFileProperties.ACCESS_LOGIN.equalsIgnoreCase(properties.getAccess())
                        && ScorpioFileProperties.EXPOSURE_EMBEDDED.equalsIgnoreCase(properties.getExposure())) {
                    throw new FrameworkException(FileReason.FILE_PROFILE_MISCONFIGURED);
                }
            }
            return written;
        }
        if (hasLedgerStores) {
            throw new FrameworkException(FileReason.FILE_PROFILE_MISCONFIGURED);
        }
        properties.setProfile(ScorpioFileProperties.PROFILE_PATH);
        properties.setGovernance(false);
        validateDomain(properties.resolvedDomain());
        return ScorpioFileProperties.PROFILE_PATH;
    }

    /**
     * @param domain resolved domain
     */
    public static void validateDomain(String domain) {
        if (!StringUtils.hasText(domain) || !DOMAIN.matcher(domain).matches()) {
            throw new FrameworkException(FileReason.FILE_DOMAIN_REQUIRED);
        }
        try {
            URI uri = URI.create(domain);
            if (Objects.nonNull(uri.getPath()) && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) {
                throw new FrameworkException(FileReason.FILE_DOMAIN_REQUIRED);
            }
        } catch (IllegalArgumentException ex) {
            throw new FrameworkException(FileReason.FILE_DOMAIN_REQUIRED);
        }
    }

    private static void validateKnown(String profile) {
        switch (profile.toLowerCase(Locale.ROOT)) {
            case ScorpioFileProperties.PROFILE_PATH,
                    ScorpioFileProperties.PROFILE_OBJECT,
                    ScorpioFileProperties.PROFILE_TRANSFER,
                    ScorpioFileProperties.PROFILE_LIBRARY,
                    ScorpioFileProperties.PROFILE_OPS -> {
            }
            default -> throw new FrameworkException(FileReason.FILE_PROFILE_MISCONFIGURED);
        }
    }
}
