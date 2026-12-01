package com.lvpb.scorpio.framework.core.region;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * IP 归属地信息（ip2region 查询结果的结构化表达）
 *
 * <p>五段式与 ip2region 原始格式"国家|区域|省份|城市|ISP"一一对应；
 * "0" 表示数据中该项未知（ip2region 库的占位约定，原样保留）。</p>
 *
 * @param country  国家
 * @param region   区域
 * @param province 省份
 * @param city     城市
 * @param isp      运营商
 * @author lvpb
 */
public record IpRegionInfo(String country, String region, String province, String city, String isp) {

    /**
     * 按"国家|区域|省份|城市|ISP"原始格式解析。
     *
     * @param raw 原始五段式字符串
     * @return 结构化信息
     */
    public static IpRegionInfo fromRaw(@Nullable String raw) {
        String[] parts = ObjectUtil.isNull(raw) ? new String[0] : raw.split("\\|");
        return new IpRegionInfo(
                part(parts, 0), part(parts, 1), part(parts, 2), part(parts, 3), part(parts, 4));
    }

    /**
     * 还原"国家|区域|省份|城市|ISP"合并格式。
     *
     * @return 合并格式字符串
     */
    public String toRaw() {
        return country + "|" + region + "|" + province + "|" + city + "|" + isp;
    }

    private static String part(String[] parts, int index) {
        if (index < parts.length) {
            return StrUtil.nullToEmpty(parts[index]);
        }
        return "";
    }
}
