package com.lvpb.scorpio.framework.sso.spi;

import java.util.List;

/**
 * SSO 接入方数据 SPI。官方注册表没有数据加载口，由业务实现本接口提供接入方。
 *
 * <p><b>缺口背景</b>：官方 SSO clients 注册只有 yml/代码注册
 * （{@code SaSsoServerConfig.addClient}），无 Data Loader——DB 化注册表是
 * scorpio 必做项（SSO 官方没有 DataLoader，数据由业务提供）。</p>
 *
 * <p><b>消费链</b>：启动期 {@code SsoClientDataBridge} 经
 * {@link #loadClients()} 全量加载，转译注册进官方
 * {@code SaSsoManager.getServerConfig().clients} Map；运行时 redirect 校验走
 * 官方注册表查询（getClientNotNull）——SPI 仅启动期消费，热更新属 backlog
 * （重新加载后调 addClient 覆盖即可）。</p>
 *
 * <p><b>双路线</b>：未实现本 SPI 时回退官方 {@code sa-token.sso-server.clients.*}；
 * SPI 与 yml <strong>双空</strong> 且 {@code scorpio.sso.server.enabled=true} →
 * 启动失败（{@code SSO_CLIENT_PROVIDER_REQUIRED}）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface SsoClientProvider {

    /**
     * 全量加载接入方注册表（启动期调用一次）。
     *
     * @return 接入方配置列表（空列表合法——无接入方的空认证中心）
     */
    List<SsoClientConfig> loadClients();
}
