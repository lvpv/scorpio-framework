package com.lvpb.scorpio.framework.open.web;

/**
 * 贡献给 auth 的免登录规则（方法 + Spring 路径模式）。
 *
 * <p>{@code method} 为 {@code *} 时表示该模式的全部 HTTP 方法（配置路径）。</p>
 *
 * @param method  HTTP 方法或 *
 * @param pattern Spring / PathPattern 路径
 * @author lvpb
 * @since 2026-12-16
 */
public record OpenWhitelistRule(String method, String pattern) {
}
