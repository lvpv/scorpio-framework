package com.lvpb.scorpio.framework.core.exception;

/**
 * core 机制失败原因（无 11 位码）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public enum CoreReason implements FrameworkReason {

    /** IP 归属地库未按约定放置 */
    IP_REGION_LIBRARY_MISSING("IP 归属地库未找到——请按约定放置 xdb 或 IpRegionParser.init(path)"),

    /** ip2region 库文件加载失败 */
    IP_REGION_LOAD_FAILED("ip2region 库加载失败"),

    /** IP 归属地查询失败 */
    IP_REGION_QUERY_FAILED("IP 归属地查询失败");

    /** 面向运维/开发的说明文案 */
    private final String message;

    CoreReason(String message) {
        this.message = message;
    }

    /** {@inheritDoc} */
    @Override
    public String module() {
        return "core";
    }

    /** {@inheritDoc} */
    @Override
    public String reason() {
        return name();
    }

    /** {@inheritDoc} */
    @Override
    public String message() {
        return message;
    }
}
