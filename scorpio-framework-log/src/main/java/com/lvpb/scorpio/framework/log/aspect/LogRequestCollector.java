package com.lvpb.scorpio.framework.log.aspect;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.region.IpRegionInfo;
import com.lvpb.scorpio.framework.core.region.IpRegionParser;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 日志请求采集器（39 号评审纠偏件——RequestContext 断链的自采修正）。
 *
 * <p><b>纠偏背景</b>：{@code RequestContext.set()} 全项目零调用（web 的
 * TraceContextFilter 只写 TraceContext/MDC，RequestInfo 无写入者）——切面
 * 采集不能依赖它。本采集器从 {@link HttpServletRequest} 直取六件
 * （traceId 取 TraceContext[MDC 同源]/clientIp 取 RemoteAddr
 * [XFF 可信链归 web 演进项]/userAgent/clientCode/pagePath/pageTitle）。
 * web 后续补 RequestInfoFilter 时本类可优先取 RequestContext——
 * 演进项登记。</p>
 *
 * @author lvpb
 */
public final class LogRequestCollector {

    /**
     * 页面路径 Header（展示字段——不可作可信审计事实，36 号卡 5.7 原文）
     */
    private static final String HEADER_PAGE_PATH = "X-Page-Path";

    /**
     * 页面标题 Header（同上）
     */
    private static final String HEADER_PAGE_TITLE = "X-Page-Title";

    /**
     * 客户端类型 Header
     */
    private static final String HEADER_CLIENT_CODE = "X-Client-Code";

    private LogRequestCollector() {
    }

    /**
     * 采集请求六件（traceId/clientIp/userAgent/clientCode/pagePath/pageTitle）。
     *
     * @param request 当前请求
     * @return 采集结果
     */
    public static Collected collect(HttpServletRequest request) {
        return new Collected(
                StrUtil.nullToEmpty(TraceContext.getTraceId()),
                StrUtil.nullToEmpty(request.getRemoteAddr()),
                StrUtil.nullToEmpty(request.getHeader("User-Agent")),
                StrUtil.nullToEmpty(request.getHeader(HEADER_CLIENT_CODE)),
                StrUtil.nullToEmpty(request.getHeader(HEADER_PAGE_PATH)),
                StrUtil.nullToEmpty(request.getHeader(HEADER_PAGE_TITLE)),
                request.getMethod(),
                request.getRequestURI());
    }

    /**
     * 地点解析（ip2region——失败返回空串不影响日志主体）。
     *
     * @param clientIp 客户端 IP
     * @return 地点（如"新疆乌鲁木齐"——解析失败空串）
     */
    public static String locate(@Nullable String clientIp) {
        if (StrUtil.isBlank(clientIp)) {
            return "";
        }
        try {
            IpRegionInfo info = IpRegionParser.of(clientIp);
            if (ObjectUtil.isNotNull(info)) {
                return regionText(info);
            }
        } catch (Exception e) {
            // 解析失败不影响日志主体——空串降级
        }
        return "";
    }

    /**
     * 归属地友好文本（省份+城市拼接——过滤 ip2region "0" 占位段）。
     *
     * @param info 归属地信息
     * @return 如"新疆乌鲁木齐"（全未知返回空串）
     */
    private static String regionText(IpRegionInfo info) {
        StringBuilder text = new StringBuilder();
        appendKnown(text, info.province());
        appendKnown(text, info.city());
        return text.toString();
    }

    /**
     * 追加非占位段（"0" 为 ip2region 未知占位——跳过）。
     */
    private static void appendKnown(StringBuilder text, String part) {
        if (StrUtil.isNotBlank(part) && !"0".equals(part)) {
            text.append(part);
        }
    }

    /**
     * 采集结果（八件——切面直消费）。
     *
     * @param traceId    链路标识（TraceContext——MDC 同源）
     * @param clientIp   客户端 IP（RemoteAddr——XFF 可信链归 web 演进）
     * @param userAgent  UA
     * @param clientCode 客户端类型
     * @param pagePath   页面路径（展示字段）
     * @param pageTitle  页面标题（展示字段）
     * @param method     HTTP 方法
     * @param uri        请求 URI
     */
    public record Collected(
            String traceId,
            String clientIp,
            String userAgent,
            String clientCode,
            String pagePath,
            String pageTitle,
            String method,
            String uri) {
    }
}
