package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.model.OutboundRequest;
import com.lvpb.scorpio.framework.outbound.scene.OutboundScene;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 outbound 探针：回环目标被 SSRF 拒绝。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/outbound")
public class PlatformOutboundController {

    private final SecureOutboundClient outboundClient;

    public PlatformOutboundController(SecureOutboundClient outboundClient) {
        this.outboundClient = outboundClient;
    }

    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        Map<String, Object> body = new LinkedHashMap<>();
        try {
            outboundClient.execute(OutboundRequest.of(
                    OutboundScene.JOB_WEBHOOK.scene(),
                    "GET",
                    "http://127.0.0.1:9/health"));
            body.put("ok", false);
            body.put("blocked", false);
        } catch (BusinessException ex) {
            body.put("ok", ex.getCode() == CoreExceptionCode.FORBIDDEN.code());
            body.put("blocked", true);
            body.put("code", ex.getCode());
        }
        return ActionResult.success(body);
    }
}
