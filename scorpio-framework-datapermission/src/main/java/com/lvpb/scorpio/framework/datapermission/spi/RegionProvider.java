package com.lvpb.scorpio.framework.datapermission.spi;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * 行政区划子树 SPI（19 号规格——四 SPI 之四；REGION 范围数据源，Q6 裁决完整内置）
 *
 * <p><b>职责切分</b>（Q6 裁决）：框架内置"判定逻辑"（省级放行 / 市级及以下
 * IN 集合），区划树数据由本 SPI 提供——深度语义自答（业务返回的集合决定层级深度，
 * 框架不写死递归——默认参考实现按区县级）。</p>
 *
 * <p><b>热路径契约</b>（Q8）：区划树变更频率极低，实现方自缓存（推荐启动期快照）。</p>
 *
 * @author lvpb
 */
public interface RegionProvider {

    /**
     * 查询区划"本级及以下"编码集（REGION 范围的 IN 集合值）。
     *
     * <p>深度自答：市级用户传入 150100 → 业务决定返回 {150100, 150102, 150103}
     * （本级+区县，forge 一层语义）还是递归到街道/站房全量——框架只做 IN 拼装。</p>
     *
     * @param regionCode 用户区划编码（UserInfo.regionCode）
     * @param level      用户区划级别（UserInfo.regionLevel——1=省 2=市 3=区县；
     *                   省级由框架直接放行不调本方法）
     * @return 编码集（含本级——空集时框架按 1=0 恒假兜底）
     */
    @NonNull
    Set<String> loadDescendantCodes(@Nullable String regionCode, @Nullable Integer level);
}
