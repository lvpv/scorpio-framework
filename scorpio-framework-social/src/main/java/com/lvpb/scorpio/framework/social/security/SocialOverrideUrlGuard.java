package com.lvpb.scorpio.framework.social.security;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 社交覆盖 URL 硬拒：配置覆盖不得指向本机 / 私网 / 链路本地 / 云元数据。
 *
 * <p>默认官方 URL 不校验；仅当业务显式覆盖 authorize/token/userInfo 时执行。
 * 与 outbound BLOCKED 同级收口，不引入 outbound 硬依赖。</p>
 *
 * @author lvpb
 */
public final class SocialOverrideUrlGuard {

    private SocialOverrideUrlGuard() {
    }

    /**
     * 若 override 非空，校验最终 URL 不得命中 BLOCKED 类地址。
     *
     * @param override 配置覆盖（可空=用默认，跳过）
     * @param resolved 最终选用 URL
     */
    public static void assertSafeOverride(@Nullable String override, @NonNull String resolved) {
        if (StrUtil.isBlank(override)) {
            return;
        }
        assertSafeUrl(resolved);
    }

    /**
     * 校验 URL：仅 http(s)、无 userinfo；解析到的每个 IP 不得私网/本机/元数据。
     *
     * @param rawUrl 目标
     */
    public static void assertSafeUrl(@NonNull String rawUrl) {
        URI uri;
        try {
            uri = new URI(rawUrl.trim());
        } catch (URISyntaxException ex) {
            throw bad("社交覆盖 URL 非法");
        }
        String scheme = StrUtil.nullToEmpty(uri.getScheme()).toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            throw bad("社交覆盖 URL 仅支持 http(s)");
        }
        if (!uri.isAbsolute() || StrUtil.isNotBlank(uri.getRawUserInfo()) || StrUtil.isBlank(uri.getHost())) {
            throw bad("社交覆盖 URL 禁止 userinfo / 相对地址");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if ("localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")) {
            throw bad("社交覆盖 URL 禁止本机域名: " + host);
        }
        if ("metadata.google.internal".equals(host) || host.endsWith(".internal")) {
            throw bad("社交覆盖 URL 禁止内网域名: " + host);
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw bad("社交覆盖 URL 主机无法解析: " + host);
        }
        for (InetAddress address : addresses) {
            if (isBlocked(address)) {
                throw bad("社交覆盖 URL 命中禁发地址: " + address.getHostAddress());
            }
        }
    }

    private static boolean isBlocked(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            // 169.254.0.0/16 link-local already；云元数据 169.254.169.254
            if (raw[0] == (byte) 169 && raw[1] == (byte) 254) {
                return true;
            }
            // 100.64.0.0/10 CGNAT
            if (raw[0] == 100 && (raw[1] & 0xC0) == 64) {
                return true;
            }
            // 0.0.0.0/8
            if (raw[0] == 0) {
                return true;
            }
        }
        if (raw.length == 16) {
            // ULA fc00::/7
            if ((raw[0] & 0xfe) == 0xfc) {
                return true;
            }
            // IPv4-mapped → 再判
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                if (raw[i] != 0) {
                    mapped = false;
                    break;
                }
            }
            if (mapped && raw[10] == (byte) 0xff && raw[11] == (byte) 0xff) {
                byte[] v4 = {raw[12], raw[13], raw[14], raw[15]};
                try {
                    return isBlocked(InetAddress.getByAddress(v4));
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }
        }
        return false;
    }

    private static BusinessException bad(String message) {
        return new BusinessException(CoreExceptionCode.INVALID_PARAM, message);
    }
}
