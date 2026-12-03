/**
 * Auth 模块对外 SPI（按功能分包）。
 *
 * <ul>
 *   <li>{@code spi.user} —— 用户/权限数据（AuthProvider）</li>
 *   <li>{@code spi.apikey} —— 机器身份 ApiKey</li>
 *   <li>{@code spi.ip} —— IP 访问规则</li>
 *   <li>{@code spi.path} —— 鉴权白名单路径贡献</li>
 *   <li>{@code spi.policy} —— 策略鉴权判读</li>
 *   <li>{@code spi.satoken} —— Sa-Token 可运营设置（DB → SaStrategy）</li>
 * </ul>
 */
package com.lvpb.scorpio.framework.auth.spi;
