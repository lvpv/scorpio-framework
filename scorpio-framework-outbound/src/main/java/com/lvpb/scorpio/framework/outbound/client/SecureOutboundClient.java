package com.lvpb.scorpio.framework.outbound.client;

import com.lvpb.scorpio.framework.outbound.model.OutboundRequest;
import com.lvpb.scorpio.framework.outbound.model.OutboundResponse;

/**
 * 受控出站客户端（平台唯一出站交通工具）。
 *
 * <p>业务不要自建 OkHttp、RestTemplate 或 WebClient。主动
 * 访问外部 HTTP 服务经本接口（"唯一受控出站出口"）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface SecureOutboundClient {

    /**
     * 执行出站请求（全防线链内部自动走完——白名单/SSRF/大小/超时/审计/签名）。
     *
     * @param request 出站请求
     * @return 响应（2xx/4xx/5xx 均返回——业务按状态码自判；网络异常抛出）
     * @throws com.lvpb.scorpio.framework.core.exception.FrameworkException 策略拒绝或调用失败
     */
    OutboundResponse execute(OutboundRequest request);
}
