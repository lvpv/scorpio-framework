package com.lvpb.scorpio.example.genericweb;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用项目演示接口。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/demo")
public class DemoController {

    @GetMapping("/ping")
    public ActionResult<String> ping() {
        return ActionResult.success("pong");
    }

    @GetMapping("/page")
    public ActionResult<PageResult<String>> page(PageRequest request) {
        return ActionResult.success(PageResult.of(
                request.getSafePageNum(),
                request.getSafePageSize(),
                1L,
                List.of("item-1")));
    }

    @GetMapping("/biz-error")
    public ActionResult<Void> bizError() {
        throw new BusinessException(CoreExceptionCode.DATA_NOT_FOUND);
    }
}
