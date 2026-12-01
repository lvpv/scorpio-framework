package com.lvpb.scorpio.example.generictenant;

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
 * FIELD 隔离工单演示。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/tickets")
@RequiredArgsConstructor
public class TicketController {

    /** 示例工单 Mapper */
    private final DemoTicketMapper ticketMapper;

    /**
     * 创建工单（租户列由上下文填充）。
     *
     * @param ticket 入参
     * @return 新主键
     */
    @PostMapping
    public ActionResult<Long> create(@RequestBody DemoTicket ticket) {
        ticketMapper.insert(ticket);
        return ActionResult.success(ticket.getId());
    }

    /**
     * 分页查询本租户工单。
     *
     * @param request 分页
     * @return 分页结果
     */
    @GetMapping
    public ActionResult<PageResult<DemoTicket>> page(PageRequest request) {
        return ActionResult.success(ticketMapper.selectPage(request, null));
    }
}
