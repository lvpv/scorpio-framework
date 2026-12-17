package com.lvpb.scorpio.framework.outbound.security;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 出站 IP 分类器，覆盖 IPv4 与 IPv6。
 *
 * <p>BLOCKED 任何档位、任何白名单都不可放。PRIVATE 仅内置 JOB_RPC/FLOW_API
 * 且 PLATFORM 行显式 allowPrivate 才可能放行。本机网卡地址一律 BLOCKED；
 * 网卡枚举失败则<b>全部地址 BLOCKED</b>（失败关闭）。</p>
 *
 * <p>IPv6：非全球地址 BLOCKED；6to4（2002::/16）BLOCKED；NAT64 64:ff9b::/96 BLOCKED；
 * AWS IMDSv6 {@code fd00:ec2::254} 在 ULA 判断之前 BLOCKED。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class OutboundIpAddressClassifier {

    private static final byte[] AWS_IMDS_V6 = {
            (byte) 0xfd, 0x00, 0x0e, (byte) 0xc2,
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, 0, 0x02, 0x54
    };

    /**
     * 同包测试缝。生产路径走真实网卡枚举。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @FunctionalInterface
    interface NicLookup {
        Set<InetAddress> lookup() throws SocketException;
    }

    private static volatile NicLookup nicLookup = OutboundIpAddressClassifier::discoverLocalAddresses;

    private OutboundIpAddressClassifier() {
    }

    /**
     * 地址分类。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public enum AddressType {

        /**
         * 公网
         */
        PUBLIC,

        /**
         * 私网（RFC1918 / ULA）
         */
        PRIVATE,

        /**
         * 硬拒
         */
        BLOCKED
    }

    /**
     * 替换网卡枚举（测试）。传抛错实现即模拟枚举失败。
     *
     * @param lookup 枚举函数
     */
    static void useNicLookup(NicLookup lookup) {
        nicLookup = lookup;
    }

    /**
     * 恢复真实网卡枚举。
     */
    static void resetNicLookup() {
        nicLookup = OutboundIpAddressClassifier::discoverLocalAddresses;
    }

    /**
     * 分类单地址。枚举失败时返回 BLOCKED。
     *
     * @param address 已解析地址
     * @return 分类
     */
    public static AddressType classify(InetAddress address) {
        if (Objects.isNull(address)) {
            return AddressType.BLOCKED;
        }
        Set<InetAddress> locals;
        try {
            locals = nicLookup.lookup();
            if (Objects.isNull(locals)) {
                return AddressType.BLOCKED;
            }
        } catch (Exception ex) {
            return AddressType.BLOCKED;
        }
        if (matchesLocal(address, locals)) {
            return AddressType.BLOCKED;
        }
        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            return classifyIpv4(raw);
        }
        if (raw.length == 16 && isIpv4Mapped(raw)) {
            byte[] ipv4 = new byte[4];
            System.arraycopy(raw, 12, ipv4, 0, 4);
            return classifyIpv4(ipv4);
        }
        if (raw.length == 16) {
            return classifyIpv6(address, raw);
        }
        return AddressType.BLOCKED;
    }

    /**
     * 全量解析并拒绝 BLOCKED（含本机网卡与枚举失败）。私网原样返回，由策略决定。
     *
     * @param host 规范化 host
     * @return 解析地址
     */
    public static List<InetAddress> resolveAndAssertNotBlocked(String host) {
        InetAddress[] resolved;
        try {
            resolved = InetAddress.getAllByName(host);
        } catch (Exception ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_ADDRESS_BLOCKED, ex);
        }
        if (resolved.length == 0) {
            throw new FrameworkException(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
        }
        List<InetAddress> addresses = List.of(resolved);
        for (InetAddress address : addresses) {
            if (classify(address) == AddressType.BLOCKED) {
                throw new FrameworkException(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
            }
        }
        return addresses;
    }

    private static AddressType classifyIpv4(byte[] bytes) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        int third = bytes[2] & 0xff;
        int fourth = bytes[3] & 0xff;
        if (first == 10
                || (first == 172 && second >= 16 && second <= 31)
                || (first == 192 && second == 168)) {
            return AddressType.PRIVATE;
        }
        boolean blocked = first == 0
                || first == 127
                || first >= 224
                || (first == 100 && second >= 64 && second <= 127)
                || (first == 169 && second == 254)
                || (first == 168 && second == 63 && third == 129 && fourth == 16)
                || (first == 192 && second == 0 && third == 0)
                || (first == 192 && second == 0 && third == 2)
                || (first == 192 && second == 88 && third == 99)
                || (first == 198 && (second == 18 || second == 19))
                || (first == 198 && second == 51 && third == 100)
                || (first == 203 && second == 0 && third == 113);
        return blocked ? AddressType.BLOCKED : AddressType.PUBLIC;
    }

    private static AddressType classifyIpv6(InetAddress address, byte[] bytes) {
        // 云元数据在 ULA 之前，否则 fd00:ec2::254 会被当成私网
        if (isAwsIpv6Metadata(bytes) || isNat64WellKnown(bytes)) {
            return AddressType.BLOCKED;
        }
        if ((bytes[0] & 0xfe) == 0xfc) {
            return AddressType.PRIVATE;
        }
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return AddressType.BLOCKED;
        }
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        int third = bytes[2] & 0xff;
        int fourth = bytes[3] & 0xff;
        boolean globallyRoutable = (first & 0xe0) == 0x20;
        boolean ietfSpecial = first == 0x20 && second == 0x01 && (third == 0x00 || third == 0x01);
        boolean documentation = first == 0x20 && second == 0x01 && third == 0x0d && fourth == 0xb8;
        boolean orchidV2 = first == 0x20 && second == 0x01 && third >= 0x20 && third <= 0x2f;
        boolean sixToFour = first == 0x20 && second == 0x02;
        boolean documentationV2 = first == 0x3f && second == 0xff && (third & 0xf0) == 0;
        if (!globallyRoutable || ietfSpecial || documentation || orchidV2 || sixToFour || documentationV2) {
            return AddressType.BLOCKED;
        }
        return AddressType.PUBLIC;
    }

    private static boolean isAwsIpv6Metadata(byte[] bytes) {
        return Arrays.equals(bytes, AWS_IMDS_V6);
    }

    /**
     * NAT64 周知前缀 64:ff9b::/96。
     */
    private static boolean isNat64WellKnown(byte[] bytes) {
        return (bytes[0] & 0xff) == 0x00
                && (bytes[1] & 0xff) == 0x64
                && (bytes[2] & 0xff) == 0xff
                && (bytes[3] & 0xff) == 0x9b
                && bytes[4] == 0 && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 0
                && bytes[8] == 0 && bytes[9] == 0 && bytes[10] == 0 && bytes[11] == 0;
    }

    private static boolean isIpv4Mapped(byte[] bytes) {
        for (int index = 0; index < 10; index++) {
            if (bytes[index] != 0) {
                return false;
            }
        }
        return (bytes[10] & 0xff) == 0xff && (bytes[11] & 0xff) == 0xff;
    }

    private static boolean matchesLocal(InetAddress address, Set<InetAddress> locals) {
        byte[] raw = canonicalIp(address.getAddress());
        for (InetAddress local : locals) {
            if (Objects.nonNull(local) && Arrays.equals(raw, canonicalIp(local.getAddress()))) {
                return true;
            }
        }
        return false;
    }

    private static byte[] canonicalIp(byte[] raw) {
        if (raw.length == 16 && isIpv4Mapped(raw)) {
            byte[] ipv4 = new byte[4];
            System.arraycopy(raw, 12, ipv4, 0, 4);
            return ipv4;
        }
        return raw;
    }

    private static Set<InetAddress> discoverLocalAddresses() throws SocketException {
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        if (Objects.isNull(interfaces)) {
            throw new SocketException("NetworkInterface.getNetworkInterfaces() 返回空");
        }
        Set<InetAddress> addresses = new HashSet<>();
        for (NetworkInterface networkInterface : Collections.list(interfaces)) {
            addresses.addAll(Collections.list(networkInterface.getInetAddresses()));
        }
        return Set.copyOf(addresses);
    }
}
