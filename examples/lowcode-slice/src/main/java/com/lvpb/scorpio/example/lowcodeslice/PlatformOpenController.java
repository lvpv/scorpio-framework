package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 open 探针：显式降级验签的开放通路。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/open")
public class PlatformOpenController {

    @OpenApi(sign = false, rateLimit = false, audit = false)
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        body.put("channel", "open");
        return ActionResult.success(body);
    }
}
