package com.lvpb.scorpio.framework.outbound.security;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.springframework.core.annotation.Order;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.List;

/**
 * 出站 IP 分类器（29 号 Q5——18 网段拦截清单 + 本机网卡动态枚举）。
 *
 * <p><b>三分类两语义</b>：BLOCKED（硬拒——任何白名单任何档位不可放）/ PRIVATE
 * （规则放行——三条件）/ PUBLIC（按档位）。本机网卡<b>运行时动态枚举</b>（修
 * forge 问题 10 启动缓存坑——容器 IP 易变，现场取才准）。</p>
 *
 * <p>归 {@link Order#LOWEST_PRECEDENCE} 无关——非 Spring 组件，纯函数。</p>
 *
 * @author lvpb
 */
public final class OutboundIpAddressClassifier {

    private OutboundIpAddressClassifier() {
    }

    /**
     * 地址分类。
     */
    public enum AddressType {

        /**
         * 公网（按白名单档位准入）
         */
        PUBLIC,

        /**
         * 私网（RFC1918/ULA——三条件规则放行）
         */
        PRIVATE,

        /**
         * 硬拒（任何规则不可放行——防火墙级）
         */
        BLOCKED
    }

    /**
     * 分类单地址。
     *
     * @param address 已解析地址
     * @return 分类结果
     */
    public static AddressType classify(InetAddress address) {
        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            return classifyIpv4(raw);
        }
        return classifyIpv6(address, raw);
    }

    private static AddressType classifyIpv4(byte[] b) {
        int b0 = b[0] & 0xff;
        int b1 = b[1] & 0xff;
        // 云元数据 169.254.0.0/16（169.254.169.254 为头号目标——BLOCKED 不可放行）
        if (b0 == 169 && b1 == 254) {
            return AddressType.BLOCKED;
        }
        // 0.0.0.0/8 / 127.0.0.0/8（回环）
        if (b0 == 0 || b0 == 127) {
            return AddressType.BLOCKED;
        }
        // 100.64.0.0/10（运营商级 NAT——SSRF 中转风险）
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return AddressType.BLOCKED;
        }
        // 192.0.0.0/24 / 192.0.2.0/24（TEST-NET-1）/ 198.51.100.0/24 / 203.0.113.0/24（文档段）
        if ((b0 == 192 && b1 == 0 && (b[2] & 0xff) == 0)
                || (b0 == 192 && b1 == 0 && (b[2] & 0xff) == 2)
                || (b0 == 198 && b1 == 51 && (b[2] & 0xff) == 100)
                || (b0 == 203 && b1 == 0 && (b[2] & 0xff) == 113)) {
            return AddressType.BLOCKED;
        }
        // 198.18.0.0/15（基准测试段）
        if (b0 == 198 && (b1 == 18 || b1 == 19)) {
            return AddressType.BLOCKED;
        }
        // 224.0.0.0/4（组播）/ 240.0.0.0/4（保留）
        if (b0 >= 224) {
            return AddressType.BLOCKED;
        }
        // RFC1918 私网（PRIVATE——规则放行语义）
        if (b0 == 10 || (b0 == 172 && b1 >= 16 && b1 <= 31) || (b0 == 192 && b1 == 168)) {
            return AddressType.PRIVATE;
        }
        return AddressType.PUBLIC;
    }

    private static AddressType classifyIpv6(InetAddress address, byte[] b) {
        // IPv4-mapped IPv6（::ffff:x.x.x.x——按内嵌 IPv4 分类，映射私网/回环同样拦）
        if (isIpv4Mapped(b)) {
            byte[] v4 = new byte[4];
            System.arraycopy(b, 12, v4, 0, 4);
            return classifyIpv4(v4);
        }
        // loopback（::1）
        if (address.isLoopbackAddress()) {
            return AddressType.BLOCKED;
        }
        // link-local（fe80::/10）
        if ((b[0] & 0xff) == 0xfe && (b[1] & 0xc0) == 0x80) {
            return AddressType.BLOCKED;
        }
        // ULA（fc00::/7——私网语义）
        if ((b[0] & 0xfe) == 0xfc) {
            return AddressType.PRIVATE;
        }
        // multicast（ff00::/8）/ unspecified（::）
        if ((b[0] & 0xff) == 0xff || isAllZero(b)) {
            return AddressType.BLOCKED;
        }
        return AddressType.PUBLIC;
    }

    private static boolean isIpv4Mapped(byte[] b) {
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff;
    }

    private static boolean isAllZero(byte[] b) {
        for (byte x : b) {
            if (x != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 本机网卡地址清单（运行时动态枚举——每次校验现场取，容器 IP 易变）。
     *
     * @return 全部非回环地址（空=枚举失败——本机防线缺席降级放行公网语义）
     */
    public static List<InetAddress> localAddresses() {
        try {
            return Collections.list(NetworkInterface.getNetworkInterfaces()).stream()
                    .flatMap(nic -> Collections.list(nic.getInetAddresses()).stream())
                    .filter(addr -> !addr.isLoopbackAddress())
                    .toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    /**
     * 全量解析并分类（防多 IP 迷惑——任一 BLOCKED 即拒，非只看第一个；Q5）。
     *
     * @param host 归一化 host
     * @return 全部解析地址
     * @throws BusinessException BLOCKED（含本机网卡命中）或解析失败（同拒）
     */
    public static List<InetAddress> resolveAndAssertNotBlocked(String host) {
        List<InetAddress> addresses;
        try {
            addresses = List.of(java.net.InetAddress.getAllByName(host));
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        List<InetAddress> localAddresses = localAddresses();
        for (InetAddress address : addresses) {
            AddressType type = classify(address);
            if (type == AddressType.BLOCKED
                    || localAddresses.stream().anyMatch(local -> local.equals(address))) {
                throw new BusinessException(CoreExceptionCode.FORBIDDEN);
            }
        }
        return addresses;
    }
}
