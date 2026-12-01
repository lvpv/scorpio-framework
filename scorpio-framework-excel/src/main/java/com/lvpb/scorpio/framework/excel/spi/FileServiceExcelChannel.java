package com.lvpb.scorpio.framework.excel.spi;

import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileUploadCommand;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;

import java.io.InputStream;

/**
 * file 在场时的通道桥实现（装配层内部件——excel 业务面只见 {@link ExcelFileChannel}）。
 *
 * @author lvpb
 */
public class FileServiceExcelChannel implements ExcelFileChannel {

    private final FileService fileService;

    public FileServiceExcelChannel(FileService fileService) {
        this.fileService = fileService;
    }

    @Override
    public InputStream readSource(String fileId) {
        return fileService.readContent(fileId, ReadPurpose.BROWSE);
    }

    @Override
    public String publishArtifact(InputStream in, String fileName, String contentType) {
        return fileService.upload(FileUploadCommand.of(in, fileName, contentType)).fileId();
    }

    @Override
    public String presignArtifact(String fileId, java.time.Duration ttl) {
        return fileService.presign(fileId, ttl);
    }

    @Override
    public void deleteArtifact(String fileId) {
        fileService.delete(fileId);
    }
}
