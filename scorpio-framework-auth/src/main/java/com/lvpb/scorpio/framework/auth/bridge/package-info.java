/**
 * Auth 模块内 Sa-Token 官方回调 ↔ Scorpio SPI 适配桥。
 *
 * <h2>本包三桥</h2>
 * <ul>
 *   <li>{@link com.lvpb.scorpio.framework.auth.bridge.PermissionBridge}
 *       —— {@code StpInterface} → {@code AuthProvider}</li>
 *   <li>{@link com.lvpb.scorpio.framework.auth.bridge.AuthTokenListenerBridge}
 *       —— {@code SaTokenListener} → 领域事件 / 审计钩子</li>
 *   <li>{@link com.lvpb.scorpio.framework.auth.bridge.ApiKeyDataLoaderBridge}
 *       —— {@code SaApiKeyDataLoader} → {@code ApiKeyProvider}</li>
 * </ul>
 *
 * <h2>「六桥」跨模块落点（17 号 Q-A03）</h2>
 * <table>
 *   <tr><th>桥</th><th>模块</th><th>类</th></tr>
 *   <tr><td>权限 StpInterface</td><td>auth</td><td>PermissionBridge</td></tr>
 *   <tr><td>事件 SaTokenListener</td><td>auth</td><td>AuthTokenListenerBridge</td></tr>
 *   <tr><td>ApiKey DataLoader</td><td>auth</td><td>ApiKeyDataLoaderBridge</td></tr>
 *   <tr><td>OAuth2 DataLoader</td><td>oauth</td><td>ClientDataLoaderBridge</td></tr>
 *   <tr><td>GrantTypeHandler</td><td>oauth</td><td>grant 包策略扩展</td></tr>
 *   <tr><td>SaTokenDao / 密码</td><td>auth</td><td>config 装配 / PasswordHasher（非本包）</td></tr>
 * </table>
 *
 * <p>纪律：业务禁直接依赖 {@code cn.dev33}；桥 {@code @ConditionalOnMissingBean} 可覆盖；
 * Sa-Token 模型不外泄到 SPI。</p>
 */
package com.lvpb.scorpio.framework.auth.bridge;
