package com.lvpb.scorpio.framework.file.spi;

/**
 * CDN 失效（契约 23——PUBLIC 降级时清公开前缀；缺省 no-op）。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public interface CdnPurge {

    /**
     * 失效一条公开地址。
     *
     * @param url 稳定公开 URL
     */
    void purge(String url);
}
