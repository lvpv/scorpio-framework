package com.lvpb.scorpio.example.genericopen;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放探针：显式降级验签/限流，验证声明登记与 Filter 链。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/open")
public class OpenPingController {

    /**
     * 公开 ping（sign/rateLimit/audit 显式关闭）。
     *
     * @return 探针
     */
    @OpenApi(sign = false, rateLimit = false, audit = false)
    @GetMapping("/ping")
    public ActionResult<Map<String, Object>> ping() {
        return ActionResult.success(Map.of("ok", true, "channel", "open"));
    }
}
