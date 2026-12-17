package com.lvpb.scorpio.framework.file.spi;

/**
 * 文件读取意图（审计判据=内容是否离站）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum ReadPurpose {

    /**
     * 浏览——列表缩略图/详情图/富文本内嵌（inline 呈现·跳审计零 insert·download_count 不计）
     */
    BROWSE,

    /**
     * 下载——下载按钮/导出/OPENAPI（attachment 头·审计·download_count 计数·内容离站）
     */
    DOWNLOAD,

    /**
     * 预览——在线看大图/PDF（inline·默认不审计·preview-audit-enabled 可开）
     */
    PREVIEW
}
