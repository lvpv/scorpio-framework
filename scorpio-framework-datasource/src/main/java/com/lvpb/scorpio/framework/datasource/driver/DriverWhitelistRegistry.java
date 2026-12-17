package com.lvpb.scorpio.framework.datasource.driver;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 驱动准入白名单注册表
 *
 * <p><b>运行时注册表</b>（唯一校验真源），条目为三元组
 * {@code (type / driverClass / urlPrefix)}：</p>
 * <ul>
 *   <li><b>空即放行、配置即执法</b>：注册表整体为空 = 不校验（零配置不拦）；
 *       非空 = 任何驱动加载与数据源注册必须命中同一三元组；</li>
 *   <li><b>双轨来源</b>：静态种子（yml 预置类型名，装配类经 DatabaseRegistry
 * 补全三元组灌入）+ 动态登记（管理端 register API——新驱动接入零发版）；</li>
 *   <li><b>持久化归平台业务</b>：本注册表为框架内存态，低代码平台把白名单存
 *       业务表并在启动时灌回（与租户注册表同模式）；</li>
 *   <li>双命中校验（url 前缀 + 驱动类命中<b>同一</b>条目——防拼装绕过）。</li>
 * </ul>
 *
 * <p>校验点：{@code DriverLoader.loadDriver}（驱动类命中）与
 * {@code addDataSource}（url+驱动类双命中，含 F3 租户库动态建源走同一闸）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class DriverWhitelistRegistry {

    /**
     * 白名单条目（type + driverClass + urlPrefix 三元组）
     *
     * @param type 类型
     * @param driverClass 驱动类名
     * @param urlPrefix URL 前缀
     */
    public record Entry(String type, String driverClass, String urlPrefix) {
    }

    /**
     * 注册表：type → Entry（ConcurrentHashMap，动态登记线程安全）
     */
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /**
     * 登记条目（管理端动态接入 / 装配类种子灌入共用）。
     *
     * @param type        类型标识（如 dm / kingbase）
     * @param driverClass 驱动类全限定名
     * @param urlPrefix   JDBC URL 前缀（如 jdbc:dm:）
     */
    public void register(@NonNull String type, @NonNull String driverClass, @NonNull String urlPrefix) {
        entries.put(type.toLowerCase(Locale.ROOT),
                new Entry(type.toLowerCase(Locale.ROOT), driverClass, urlPrefix.toLowerCase(Locale.ROOT)));
    }

    /**
     * 移除条目（下线驱动类型时调用）。
     *
     * @param type 类型标识
     */
    public void remove(@NonNull String type) {
        entries.remove(type.toLowerCase(Locale.ROOT));
    }

    /**
     * 校验驱动类（DriverLoader.loadDriver 入口校验：命中任一条目即可）。
     *
     * @param driverClass 驱动类全限定名
     * @throws FrameworkException 注册表非空且未命中时
     */
    public void checkDriverClass(@Nullable String driverClass) {
        if (isEmpty()) {
            return;
        }
        boolean hit = entries.values().stream()
                .anyMatch(entry -> entry.driverClass().equals(driverClass));
        if (!hit) {
            throw new FrameworkException(DataSourceReason.DRIVER_NOT_WHITELISTED);
        }
    }

    /**
     * 双命中校验（数据源注册入口校验：url 与驱动类须命中同一三元组
     * 防"mysql 前缀 + oracle 驱动类"的拼装绕过）。
     *
     * @param url         JDBC URL
     * @param driverClass 驱动类全限定名
     * @throws FrameworkException 注册表非空且未双命中时
     */
    public void check(@Nullable String url, @Nullable String driverClass) {
        if (isEmpty()) {
            return;
        }
        String normalizedUrl = (Objects.isNull(url) ? "" : url).toLowerCase(Locale.ROOT);
        boolean hit = entries.values().stream()
                .anyMatch(entry -> normalizedUrl.startsWith(entry.urlPrefix())
                        && entry.driverClass().equals(driverClass));
        if (!hit) {
            throw new FrameworkException(DataSourceReason.DRIVER_NOT_WHITELISTED);
        }
    }

    /**
     * 注册表是否为空（空即放行语义的判定依据）。
     *
     * @return true 表示无任何条目（不校验）
     */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * 当前全部条目（平台业务启动灌回/管理界面展示用，只读快照）。
     *
     * @return 不可变条目集
     */
    public Set<Entry> listAll() {
        return Set.copyOf(entries.values());
    }

    /**
     * 按 url 前缀识别的候选条目（平台"猜类型"辅助）。
     *
     * @param url JDBC URL
     * @return 命中条目列表
     */
    public List<Entry> matchByUrl(@Nullable String url) {
        if ((!StringUtils.hasText(url))) {
            return Collections.emptyList();
        }
        String normalizedUrl = url.toLowerCase(Locale.ROOT);
        return entries.values().stream()
                .filter(entry -> normalizedUrl.startsWith(entry.urlPrefix()))
                .toList();
    }

    /**
     * 清空（测试与重建场景）。
     */
    public void clear() {
        entries.clear();
    }

    /**
     * 是否包含指定类型（管理端判重辅助）。
     *
     * @param type 类型标识
     * @return true 表示已登记
     */
    public boolean contains(@NonNull String type) {
        return entries.containsKey(type.toLowerCase(Locale.ROOT));
    }

    /**
     * 判空工具（供调用方语义化书写）。
     *
     * @return 注册表条目数
     */
    public int size() {
        return entries.size();
    }
}
