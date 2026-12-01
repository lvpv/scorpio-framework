package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileUploadCommand;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 file 探针：本地盘上传（五 Store 内存桩；台账表归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/file")
public class PlatformFileController {

    private final FileService fileService;

    /**
     * @param fileService 文件门面
     */
    public PlatformFileController(FileService fileService) {
        this.fileService = fileService;
    }

    /**
     * 上传一小段文本并回元数据。
     *
     * @param name 文件名
     * @param body 文本内容
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "probe.txt") String name,
            @RequestParam(defaultValue = "slice-file") String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        FileMetadata meta = fileService.upload(FileUploadCommand.of(
                new ByteArrayInputStream(bytes), name, "text/plain"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", meta.fileId());
        data.put("originalName", meta.originalName());
        data.put("size", meta.size());
        data.put("ok", meta.size() == bytes.length);
        return ActionResult.success(data);
    }
}
