package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import com.lvpb.scorpio.framework.policy.web.RequestPolicyContext;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台策略探针：Filter 一次解析，平台鉴权/限流共读（策略行表在 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/policy")
public class PlatformPolicyController {

    /**
     * 回显当前请求解析策略。
     *
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        ResolvedPolicy policy = RequestPolicyContext.getPolicy();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("present", policy != null);
        if (policy != null) {
            body.put("auth", policy.auth());
            body.put("tenant", policy.tenant());
            body.put("authSource", policy.authSource().name());
        }
        return ActionResult.success(body);
    }
}
