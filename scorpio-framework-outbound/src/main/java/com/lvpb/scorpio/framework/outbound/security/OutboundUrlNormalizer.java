package com.lvpb.scorpio.framework.outbound.security;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/**
 * 出站 URL 规范化。
 *
 * <p>IDN 走 {@link IDN#toASCII(String)} 再小写。IPv6 字面量收成 JDK 文本形式，
 * 连接时由 {@link #authorityHost(String)} 补方括号。危险形态（userinfo、fragment、
 * 百分号编码 authority、八进制/十六进制/十进制 IP、通配）直接拒绝。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class OutboundUrlNormalizer {

    private static final int HTTP_PORT = 80;
    private static final int HTTPS_PORT = 443;
    private static final int MAX_HOST_LENGTH = 253;

    private OutboundUrlNormalizer() {
    }

    /**
     * 规范化目标。拒绝即抛 {@link OutboundReason#OUTBOUND_URL_INVALID}。
     *
     * @param rawUrl 业务给出的 URL
     * @return 规范化目标
     */
    public static NormalizedTarget normalize(String rawUrl) {
        if ((!StringUtils.hasText(rawUrl)) || rawUrl.length() > 2048 || hasIllegalMarkup(rawUrl)) {
            throw url();
        }
        URI source;
        try {
            source = new URI(rawUrl.trim());
        } catch (URISyntaxException ex) {
            throw url();
        }
        String scheme = (Objects.isNull(source.getScheme()) ? "" : source.getScheme()).toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw url();
        }
        if (!source.isAbsolute() || source.isOpaque() || (!StringUtils.hasText(source.getRawAuthority()))) {
            throw url();
        }
        String rawAuthority = source.getRawAuthority();
        if (rawAuthority.indexOf('@') >= 0 || rawAuthority.indexOf('%') >= 0
                || rawAuthority.indexOf('\\') >= 0 || (StringUtils.hasText(source.getRawUserInfo()))
                || (StringUtils.hasText(source.getFragment()))) {
            throw url();
        }
        HostAndPort parsed = parseHostAndPort(source);
        String host = canonicalHostLiteral(parsed.host());
        int port = parsed.port() == -1 ? defaultPort(scheme) : parsed.port();
        if (port < 1 || port > 65535) {
            throw url();
        }
        String path = source.getRawPath();
        return new NormalizedTarget(scheme, host, port, (Objects.isNull(path) || path.isEmpty()) ? null : path);
    }

    /**
     * 把配置或规则里的 host 收成与 {@link #normalize(String)} 相同的精确值。
     *
     * @param host 主机名或 IP
     * @return 小写 ASCII / IPv6 文本
     */
    public static String canonicalHost(String host) {
        if ((!StringUtils.hasText(host))) {
            throw url();
        }
        return canonicalHostLiteral(stripBrackets(host.trim()));
    }

    /**
     * 连接用 host。IPv6 补方括号。
     *
     * @param host 规范化 host
     * @return authority 中的 host
     */
    public static String authorityHost(String host) {
        if ((!StringUtils.hasText(host))) {
            throw url();
        }
        if (host.indexOf(':') >= 0) {
            if (host.startsWith("[") && host.endsWith("]")) {
                return host;
            }
            return "[" + host + "]";
        }
        return host;
    }

    /**
     * scheme + authority，不含 path。默认端口省略。IPv6 带方括号。
     *
     * @param target 规范化目标
     * @return 源站前缀
     */
    public static String origin(NormalizedTarget target) {
        StringBuilder url = new StringBuilder(target.scheme())
                .append("://")
                .append(authorityHost(target.host()));
        boolean defaultPort = ("https".equals(target.scheme()) && target.port() == HTTPS_PORT)
                || ("http".equals(target.scheme()) && target.port() == HTTP_PORT);
        if (!defaultPort) {
            url.append(':').append(target.port());
        }
        return url.toString();
    }

    /**
     * DNS 回调主机名是否就是已裁定的目标（忽略大小写，IPv6 比较地址字节）。
     *
     * @param lookupHost OkHttp 传入的主机名
     * @param targetHost 规范化 host
     * @return 同一主机
     */
    public static boolean sameHost(@Nullable String lookupHost, @Nullable String targetHost) {
        if (Objects.isNull(lookupHost) || Objects.isNull(targetHost)) {
            return false;
        }
        String left = stripBrackets(lookupHost.trim());
        String right = stripBrackets(targetHost.trim());
        if (left.equalsIgnoreCase(right)) {
            return true;
        }
        if (left.indexOf(':') < 0 && right.indexOf(':') < 0) {
            return false;
        }
        try {
            return Arrays.equals(InetAddress.getByName(left).getAddress(),
                    InetAddress.getByName(right).getAddress());
        } catch (Exception ex) {
            return false;
        }
    }

    private static HostAndPort parseHostAndPort(URI source) {
        String rawHost = source.getHost();
        if ((StringUtils.hasText(rawHost))) {
            return new HostAndPort(stripBrackets(rawHost), source.getPort());
        }
        // JDK 对非 ASCII 主机名给出 host=null，authority 仍在。混淆 IP 走同一条再被拒绝。
        String authority = source.getRawAuthority();
        if ((!StringUtils.hasText(authority)) || authority.indexOf('[') >= 0) {
            throw url();
        }
        int colon = authority.lastIndexOf(':');
        if (colon < 0) {
            return new HostAndPort(authority, -1);
        }
        if (authority.indexOf(':') != colon) {
            throw url();
        }
        String suffix = authority.substring(colon + 1);
        if (!suffix.matches("\\d{1,5}")) {
            throw url();
        }
        int port = Integer.parseInt(suffix);
        if (port < 1 || port > 65535) {
            throw url();
        }
        return new HostAndPort(authority.substring(0, colon), port);
    }

    private static String canonicalHostLiteral(String rawHost) {
        String host = stripBrackets((Objects.isNull(rawHost) ? null : rawHost.trim()));
        if ((!StringUtils.hasText(host)) || host.indexOf('%') >= 0 || host.indexOf('*') >= 0
                || host.indexOf('/') >= 0 || host.indexOf('@') >= 0) {
            throw url();
        }
        if (host.indexOf(':') >= 0) {
            return canonicalIpv6(host);
        }
        String ascii;
        try {
            ascii = IDN.toASCII(host);
        } catch (IllegalArgumentException ex) {
            throw url();
        }
        ascii = ascii.toLowerCase(Locale.ROOT);
        if ((!StringUtils.hasText(ascii)) || ascii.length() > MAX_HOST_LENGTH) {
            throw url();
        }
        if (ascii.codePoints().anyMatch(cp -> cp <= 0x20 || cp >= 0x7f)) {
            throw url();
        }
        String[] labels = ascii.split("\\.", -1);
        for (String label : labels) {
            if ((!StringUtils.hasText(label)) || label.length() > 63
                    || label.startsWith("-") || label.endsWith("-")) {
                throw url();
            }
            if (label.startsWith("0x") || label.startsWith("0X")) {
                throw url();
            }
        }
        if (ascii.matches("^[0-9.]+$")) {
            assertDottedIpv4(ascii);
        }
        return ascii;
    }

    private static String canonicalIpv6(String body) {
        if (body.indexOf('%') >= 0) {
            throw url();
        }
        try {
            String textual = InetAddress.getByName(body).getHostAddress().toLowerCase(Locale.ROOT);
            if (textual.indexOf('%') >= 0) {
                throw url();
            }
            return textual;
        } catch (FrameworkException ex) {
            throw ex;
        } catch (Exception ex) {
            throw url();
        }
    }

    private static void assertDottedIpv4(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) {
            throw url();
        }
        for (String part : parts) {
            if (!part.matches("^(0|[1-9][0-9]{0,2})$")) {
                throw url();
            }
            if (Integer.parseInt(part) > 255) {
                throw url();
            }
        }
    }

    private static boolean hasIllegalMarkup(String rawUrl) {
        return rawUrl.indexOf('\\') >= 0 || rawUrl.indexOf('\r') >= 0 || rawUrl.indexOf('\n') >= 0
                || rawUrl.indexOf('#') >= 0 || rawUrl.indexOf(' ') >= 0 || rawUrl.indexOf('\t') >= 0;
    }

    private static String stripBrackets(String host) {
        String value = host.trim();
        if (value.startsWith("[") && value.endsWith("]") && value.length() >= 2) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static int defaultPort(String scheme) {
        return "https".equals(scheme) ? HTTPS_PORT : HTTP_PORT;
    }

    private static FrameworkException url() {
        return new FrameworkException(OutboundReason.OUTBOUND_URL_INVALID);
    }

    private record HostAndPort(String host, int port) {
    }

    /**
     * 规范化目标。path 不含 query。
     *
     * @param scheme 小写协议
     * @param host 规范化 host（IPv6 不带方括号）
     * @param port   端口
     * @param path   原始 path
     * @author lvpb
     * @since 2026-12-02
     */
    public record NormalizedTarget(String scheme, String host, int port, @Nullable String path) {
    }
}
