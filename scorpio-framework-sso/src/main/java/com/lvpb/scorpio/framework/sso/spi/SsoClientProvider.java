package com.lvpb.scorpio.framework.sso.spi;

import java.util.List;

/**
 * SSO 接入方数据 SPI（21 号规格——scorpio 必做差异项）
 *
 * <p><b>缺口背景</b>：官方 SSO clients 注册只有 yml/代码注册
 * （{@code SaSsoServerConfig.addClient}），无 Data Loader——DB 化注册表是
 * scorpio 必做项（同 oauth AuthClientProvider 哲学：框架做机制不做数据兜底）。</p>
 *
 * <p><b>消费链</b>：启动期 {@code SsoClientDataBridge} 经
 * {@link #loadClients()} 全量加载，转译注册进官方
 * {@code SaSsoManager.getServerConfig().clients} Map；运行时 redirect 校验走
 * 官方注册表查询（getClientNotNull）——SPI 仅启动期消费，热更新属 backlog
 * （重新加载后调 addClient 覆盖即可）。</p>
 *
 * <p><b>必需红线</b>：{@code scorpio.sso.server.enabled=true} 且本 SPI 无实现
 * Bean → 启动失败（SSO_CLIENT_PROVIDER_REQUIRED）。</p>
 *
 * @author lvpb
 */
public interface SsoClientProvider {

    /**
     * 全量加载接入方注册表（启动期调用一次）。
     *
     * @return 接入方配置列表（空列表合法——无接入方的空认证中心）
     */
    List<SsoClientConfig> loadClients();
}
