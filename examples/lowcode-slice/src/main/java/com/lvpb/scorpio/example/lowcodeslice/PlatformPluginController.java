package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorReader;
import com.lvpb.scorpio.framework.plugin.version.SemVer;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 plugin 探针：SemVer + 描述读取。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/plugin")
public class PlatformPluginController {

    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        PluginDescriptor descriptor = PluginDescriptorReader.read("""
                {
                  "id": "slice-plugin",
                  "name": "Slice",
                  "version": "1.0.0",
                  "edition": "community",
                  "requiresCore": ">=1.0.0",
                  "runtime": "IN_PROCESS",
                  "publisher": "lvpb"
                }
                """);
        boolean unknownRejected = false;
        try {
            PluginDescriptorReader.read(
                    "{\"id\":\"x\",\"name\":\"x\",\"version\":\"1.0.0\",\"edition\":\"community\","
                            + "\"requiresCore\":\">=1.0.0\",\"runtime\":\"IN_PROCESS\","
                            + "\"publisher\":\"lvpb\",\"unknown\":1}");
        } catch (BusinessException ex) {
            unknownRejected = ex.getCode() == CoreExceptionCode.INVALID_PARAM.code();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("semVer", SemVer.isValid(descriptor.version()));
        body.put("pluginId", descriptor.id());
        body.put("unknownRejected", unknownRejected);
        body.put("ok", SemVer.isValid(descriptor.version()) && unknownRejected);
        return ActionResult.success(body);
    }
}
