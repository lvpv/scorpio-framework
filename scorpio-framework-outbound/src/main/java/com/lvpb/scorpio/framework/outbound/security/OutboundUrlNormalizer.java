package com.lvpb.scorpio.framework.outbound.security;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 出站 URL 规范化与拒绝清单（29 号 Q5——P1 实测清单全量实现）。
 *
 * <p><b>P1 实测基础</b>：JDK URI 对 8 类危险形态<b>零兜底全通过</b>（zone id/
 * 十六进制/八进制/十进制 IPv4/userInfo/fragment/%编码 authority）——本类是
 * 唯一防线；{@code getHost()==null} 为天然拒绝哨兵（0x/%编码形态解析后 host
 * 为 null——forge 同款检查）。</p>
 *
 * @author lvpb
 */
public final class OutboundUrlNormalizer {

    private static final int HTTP_PORT = 80;
    private static final int HTTPS_PORT = 443;
    private static final int MAX_HOST_LENGTH = 253;

    private OutboundUrlNormalizer() {
    }

    /**
     * 规范化目标（拒绝清单全量——拒绝即抛）。
     *
     * @param rawUrl 业务给的目标 URL
     * @return 规范化目标（scheme/host/port/uri 不含 query 的签名用路径）
     */
    public static NormalizedTarget normalize(String rawUrl) {
        if (StrUtil.isBlank(rawUrl) || rawUrl.length() > 2048) {
            throw url();
        }
        URI source;
        try {
            source = new URI(rawUrl.trim());
        } catch (URISyntaxException e) {
            throw url();
        }
        String scheme = StrUtil.nullToEmpty(source.getScheme()).toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw url();
        }
        if (!source.isAbsolute() || source.isOpaque() || ObjectUtil.isNull(source.getRawAuthority())) {
            throw url();
        }
        // P1 实测清单：userInfo / %编码 authority / fragment / host 缺失（0x、%6d 形态哨兵）
        if (StrUtil.isNotBlank(source.getRawUserInfo()) || source.getRawAuthority().contains("%")
                || StrUtil.isNotBlank(source.getFragment()) || StrUtil.isBlank(source.getHost())) {
            throw url();
        }
        String rawHost = source.getHost();
        // zone id 拒绝（IPv6 [fe80::1%eth0] 解析后 host 带着它——P1 实测 JDK 不拦）
        if (rawHost.contains("%") || rawHost.contains("]")) {
            rawHost = rawHost.replace("]", "").replace("[", "");
            if (rawHost.contains("%")) {
                throw url();
            }
        }
        String host = normalizeHost(rawHost);
        int explicitPort = source.getPort();
        int port = explicitPort == -1 ? defaultPort(scheme) : explicitPort;
        if (port < 1 || port > 65535) {
            throw url();
        }
        return new NormalizedTarget(scheme, host, port, source.getRawPath());
    }

    /**
     * host 归一化：IPv4 变体全拒（十六进制/八进制/十进制——P1 实测 0x7f.0.0.1=127.0.0.1）；
     * 域名 IDN ASCII + 小写；IPv6 压缩形式。
     */
    private static String normalizeHost(String rawHost) {
        String host = StrUtil.trim(rawHost).toLowerCase(Locale.ROOT);
        if (StrUtil.isBlank(host) || host.length() > MAX_HOST_LENGTH) {
            throw url();
        }
        // 控制字符/空格（CR/LF 注入与解析歧义）
        if (host.codePoints().anyMatch(cp -> cp < 0x21 || cp > 0x7e && !isIpv6Char(cp))) {
            throw url();
        }
        if (host.contains(":")) {
            return normalizeIpv6(host);
        }
        // 域名段校验（空 label/连续点）
        for (String label : host.split("\\.", -1)) {
            if (StrUtil.isBlank(label)) {
                throw url();
            }
        }
        // 纯数字形态=可能 IPv4 变体：仅接受标准点分四段十进制
        if (host.matches("^[0-9.]+$")) {
            String[] parts = host.split("\\.");
            if (parts.length != 4) {
                // 十进制整数（2130706433）/八进制（0177...）/十六进制（0x...）/非四段——全拒
                throw url();
            }
            for (String part : parts) {
                if (!part.matches("^([0-9]|[1-9][0-9]|1[0-9]{2}|2[0-4][0-9]|25[0-5])$")) {
                    throw url();  // 含前导零（0177 八进制变体）或段超 255——拒
                }
            }
        }
        return host;
    }

    private static String normalizeIpv6(String host) {
        String body = host;
        if (body.startsWith("[") && body.endsWith("]")) {
            body = body.substring(1, body.length() - 1);
        }
        if (StrUtil.isBlank(body) || !body.contains(":")) {
            throw url();
        }
        try {
            java.net.InetAddress addr = java.net.InetAddress.getByName(body);
            return addr.getHostAddress();  // 系统压缩形式
        } catch (Exception e) {
            throw url();
        }
    }

    private static boolean isIpv6Char(int cp) {
        return cp == ':' || cp == '[' || cp == ']' || cp == '.' || (cp >= '0' && cp <= '9')
                || (cp >= 'a' && cp <= 'f');
    }

    private static int defaultPort(String scheme) {
        return "https".equals(scheme) ? HTTPS_PORT : HTTP_PORT;
    }

    private static BusinessException url() {
        return new BusinessException(CoreExceptionCode.INVALID_PARAM);
    }

    /**
     * 规范化目标（scheme/host/port + 签名用 path——Q6/P2-3 一次解析两用）。
     *
     * @param scheme 小写协议
     * @param host   归一化 host
     * @param port   显式或默认端口
     * @param path   原始 path（不含 query——签名串与审计共用，query 永不入签名不入审计）
     */
    public record NormalizedTarget(String scheme, String host, int port,
                                   @Nullable String path) {
    }
}
