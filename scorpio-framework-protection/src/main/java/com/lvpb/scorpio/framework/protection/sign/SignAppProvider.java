package com.lvpb.scorpio.framework.protection.sign;

import org.jspecify.annotations.Nullable;

/**
 * 签名应用凭据 SPI（25 号 Q4——22 号 backlog"多应用 DB 加载"兑现）
 *
 * <p><b>双消费方</b>：路径域 Interceptor + @Signature Interceptor（同一次
 * 验签经本 SPI 查凭据）；openapi(010) 将来编程消费同源。</p>
 *
 * <p><b>默认实现</b>（配置面）：{@code ConfigSignAppProvider}——Map 配置
 * 形态（{@code scorpio.protection.sign.apps.{appId}.secret-key}），无 DB
 * 即可用；业务需要 DB 加载时覆盖 Bean（22 号 backlog"多应用 DB 加载
 * SignAppProvider SPI"）。</p>
 *
 * <p><b>实现方纪律</b>：DB 加载实现应自缓存（凭据变更频率低）——但缓存
 * 失效策略归实现方（轮换时业务自行清理或短 TTL 缓存）；appId 未知返回
 * null（调用方 fail-closed 拒 401——不抛非受控异常给验签层）。</p>
 *
 * @author lvpb
 */
public interface SignAppProvider {

    /**
     * 按应用 ID 查凭据。
     *
     * @param appId 签名头 X-App-Id 的值
     * @return 凭据；null=未知应用（验签层拒 401）
     */
    @Nullable
    SignAppCredentials findByAppId(String appId);
}
