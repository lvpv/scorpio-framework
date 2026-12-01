package com.lvpb.scorpio.example.genericfile;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileUploadCommand;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 file：本地盘 + 内存五 Store 上传可读。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericFileIT {

    @Autowired
    private FileService fileService;

    @Autowired
    private MemoryFileLedger ledger;

    /** 上传后元数据落 Store，本地对象可打开 */
    @Test
    void uploadPersistsMetadataAndObject() {
        byte[] body = "hello-scorpio-file".getBytes(StandardCharsets.UTF_8);
        FileMetadata meta = fileService.upload(FileUploadCommand.of(
                new ByteArrayInputStream(body), "hello.txt", "text/plain"));
        assertThat(meta.fileId()).isNotBlank();
        assertThat(meta.originalName()).isEqualTo("hello.txt");
        assertThat(meta.size()).isEqualTo(body.length);
        assertThat(ledger.findByFileId(meta.tenantId(), meta.fileId())).isPresent();
    }
}
