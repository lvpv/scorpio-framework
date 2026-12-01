package com.lvpb.scorpio.framework.outbound.client;

import com.lvpb.scorpio.framework.outbound.model.OutboundRequest;
import com.lvpb.scorpio.framework.outbound.model.OutboundResponse;

/**
 * 受控出站客户端（29 号批 4——平台唯一出站交通工具）。
 *
 * <p><b>宪法</b>：业务禁止自建 OkHttp/RestTemplate/WebClient 出站——一切主动
 * 访问外部 HTTP 服务经本接口（02 号"唯一受控出站出口"）。</p>
 *
 * @author lvpb
 */
public interface SecureOutboundClient {

    /**
     * 执行出站请求（全防线链内部自动走完——白名单/SSRF/大小/超时/审计/签名）。
     *
     * @param request 出站请求
     * @return 响应（2xx/4xx/5xx 均返回——业务按状态码自判；网络异常抛出）
     * @throws com.lvpb.scorpio.framework.core.exception.BusinessException 拒绝码（白名单/BLOCKED/私网/超限/隔离）
     * @throws IllegalStateException 执行异常（超时/连接失败——含熔断快速拒绝）
     */
    OutboundResponse execute(OutboundRequest request);
}
