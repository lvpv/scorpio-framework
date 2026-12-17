package com.lvpb.scorpio.framework.excel.spi;

import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileUploadCommand;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;

import java.io.InputStream;

/**
 * file 在场时的通道桥实现（装配层内部件——excel 业务面只见 {@link ExcelFileChannel}）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class FileServiceExcelChannel implements ExcelFileChannel {

    private final FileService fileService;

    /**
     * 文件服务Excel通道。
     *
     * @param fileService 文件服务
     */
    public FileServiceExcelChannel(FileService fileService) {
        this.fileService = fileService;
    }

    /**
     * 读取导入源文件。
     *
     * @param fileId 文件标识
     * @return 结果
     */
    @Override
    public InputStream readSource(String fileId) {
        return fileService.readContent(fileId, ReadPurpose.BROWSE);
    }

    /**
     * 返回发布Artifact。
     *
     * @param in 入
     * @param fileName 文件名称
     * @param contentType 内容类型
     * @return 文本
     */
    @Override
    public String publishArtifact(InputStream in, String fileName, String contentType) {
        return fileService.upload(FileUploadCommand.of(in, fileName, contentType)).fileId();
    }

    /**
     * 生成产物的预签名地址。
     *
     * @param fileId 文件标识
     * @param ttl 存活时间
     * @return 文本
     */
    @Override
    public String presignArtifact(String fileId, java.time.Duration ttl) {
        return fileService.presign(fileId, ttl);
    }

    /**
     * 删除Artifact。
     *
     * @param fileId 文件标识
     */
    @Override
    public void deleteArtifact(String fileId) {
        fileService.delete(fileId);
    }
}
