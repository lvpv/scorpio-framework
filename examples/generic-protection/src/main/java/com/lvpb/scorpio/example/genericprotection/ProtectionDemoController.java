package com.lvpb.scorpio.example.genericprotection;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 演示业务互斥端点。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/protection")
public class ProtectionDemoController {

    /** 互斥服务 */
    private final OrderMutexService orderMutexService;

    /**
     * @param orderMutexService 互斥服务
     */
    public ProtectionDemoController(OrderMutexService orderMutexService) {
        this.orderMutexService = orderMutexService;
    }

    /**
     * 处理订单（同 orderId 互斥）。
     *
     * @param body orderId
     * @return 结果
     */
    @PostMapping("/order")
    public ActionResult<Map<String, String>> order(@RequestBody Map<String, String> body) {
        String orderId = body.get("orderId");
        return ActionResult.success(Map.of("result", orderMutexService.process(orderId)));
    }
}
