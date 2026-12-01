package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台数据权限探针：表配置 SPI 由平台提供，未登记表走 DENY。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/datapermission")
public class PlatformDatapermissionController {

    /** 表配置 SPI */
    private final DataScopeConfigProvider configProvider;

    /**
     * @param configProvider 表配置
     */
    public PlatformDatapermissionController(DataScopeConfigProvider configProvider) {
        this.configProvider = configProvider;
    }

    /**
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        Map<String, Object> body = new LinkedHashMap<>();
        var configured = configProvider.findByTableName("platform_form_row");
        body.put("formRowConfigured", configured != null);
        body.put("userIdColumn", configured == null ? null : configured.userIdColumn());
        body.put("unknownDenied", configProvider.findByTableName("unknown_biz") == null);
        return ActionResult.success(body);
    }
}
