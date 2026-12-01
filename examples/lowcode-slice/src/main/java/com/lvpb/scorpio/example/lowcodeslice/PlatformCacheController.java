package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台缓存探针：表单/字典展示标签走 GLOBAL LOCAL 缓存。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/cache")
public class PlatformCacheController {

    /** 字典缓存服务 */
    private final PlatformDictCacheService dictCacheService;

    /**
     * @param dictCacheService 字典缓存
     */
    public PlatformCacheController(PlatformDictCacheService dictCacheService) {
        this.dictCacheService = dictCacheService;
    }

    /**
     * 连续两次读同类型，第二次应命中缓存。
     *
     * @param type 字典类型
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "sex") String type) {
        String first = dictCacheService.labelOf(type);
        int afterFirst = dictCacheService.loadCount();
        String second = dictCacheService.labelOf(type);
        int afterSecond = dictCacheService.loadCount();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("label", second);
        body.put("first", first);
        body.put("loadsAfterFirst", afterFirst);
        body.put("loadsAfterSecond", afterSecond);
        body.put("cacheHit", afterSecond == afterFirst);
        return ActionResult.success(body);
    }
}
