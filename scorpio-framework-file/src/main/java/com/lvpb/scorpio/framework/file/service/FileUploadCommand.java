package com.lvpb.scorpio.framework.file.service;

import com.lvpb.scorpio.framework.file.spi.FileVisibility;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;

/**
 * 上传命令（31 号 Q5——FileService 的上传入参，双形态来源）。
 *
 * <p><b>双来源</b>：MultipartFile（Web 端点适配）或直接 stream（程序化生成——
 * excel 导出产物[G4 衔接预检]）。visibility 缺省按档位：simple=PRIVATE /
 * 平台=BUSINESS（Q8）。</p>
 *
 * @author lvpb
 */
@Builder
public record FileUploadCommand(
        InputStream stream,
        String originalName,
        String contentType,
        @Nullable Long size,
        @Nullable FileVisibility visibility,
        @Nullable String businessType,
        @Nullable String businessId,
        @Nullable Long groupId,
        @Nullable Long storageConfigId,
        @Nullable String expireAtIso,
        boolean instantUploadEnabled) {

    /**
     * 便捷构造（stream 形态——程序化上传）。
     *
     * @param stream       内容流
     * @param originalName 原始名（含扩展名）
     * @param contentType  MIME
     * @return 命令
     */
    public static FileUploadCommand of(InputStream stream, String originalName, String contentType) {
        return FileUploadCommand.builder()
                .stream(stream).originalName(originalName).contentType(contentType)
                .instantUploadEnabled(true)
                .build();
    }
}
