package com.lvpb.scorpio.framework.open.web;

import java.util.List;

/**
 * 开放路由免登录发布口（auth 在场时由条件装配接到 LiveExcludePaths）。
 *
 * <p>登记表不依赖 auth 类型。没有实现时扫描结果只留在 open 内部。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
@FunctionalInterface
public interface OpenWhitelistPublisher {

    /**
     * 发布本轮扫描到的免登录规则。
     *
     * @param rules 方法 + 路径模式
     */
    void publish(List<OpenWhitelistRule> rules);
}
