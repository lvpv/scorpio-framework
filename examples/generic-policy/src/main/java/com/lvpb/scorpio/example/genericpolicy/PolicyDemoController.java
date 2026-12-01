package com.lvpb.scorpio.example.genericpolicy;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import com.lvpb.scorpio.framework.policy.web.RequestPolicyContext;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 演示：Filter 一次解析后业务共读 RequestPolicyContext。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/policy")
public class PolicyDemoController {

    /**
     * 回显当前请求解析策略（无 Store 时走 yml 默认）。
     *
     * @return 策略摘要
     */
    @GetMapping("/resolved")
    public ActionResult<Map<String, Object>> resolved() {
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
