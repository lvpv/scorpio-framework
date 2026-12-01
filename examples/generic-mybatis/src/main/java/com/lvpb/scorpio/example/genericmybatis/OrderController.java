package com.lvpb.scorpio.example.genericmybatis;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用项目订单演示。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    /** 示例订单 Mapper */
    private final DemoOrderMapper orderMapper;

    /**
     * 创建订单（验证审计填充）。
     *
     * @param order 订单入参
     * @return 新主键
     */
    @PostMapping
    public ActionResult<Long> create(@RequestBody DemoOrder order) {
        orderMapper.insert(order);
        return ActionResult.success(order.getId());
    }

    /**
     * 分页查询订单。
     *
     * @param request 分页请求
     * @return 分页结果
     */
    @GetMapping
    public ActionResult<PageResult<DemoOrder>> page(PageRequest request) {
        return ActionResult.success(orderMapper.selectPage(request, null));
    }
}
