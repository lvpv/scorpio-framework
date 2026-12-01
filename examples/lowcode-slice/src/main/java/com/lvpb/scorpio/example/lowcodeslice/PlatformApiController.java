package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模拟平台管理端接口形态：同一 ActionResult / PageResult 契约。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/apps")
public class PlatformApiController {

    @GetMapping
    public ActionResult<PageResult<Map<String, Object>>> list(PageRequest request) {
        Map<String, Object> row = Map.of("appKey", "demo", "name", "演示应用");
        return ActionResult.success(PageResult.of(
                request.getSafePageNum(),
                request.getSafePageSize(),
                1L,
                List.of(row)));
    }

    @GetMapping("/missing")
    public ActionResult<Void> missing() {
        throw new BusinessException(CoreExceptionCode.DATA_NOT_FOUND, "应用不存在");
    }
}
