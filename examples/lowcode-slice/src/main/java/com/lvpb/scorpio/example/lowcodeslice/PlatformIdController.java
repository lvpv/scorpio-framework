package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.id.segment.SequenceFormatter;
import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台取号探针：ASSIGN_ID 同源 nextId + 格式化门面（规则表仍在平台侧）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/id")
public class PlatformIdController {

    /** ID 门面 */
    private final ScorpioIdService idService;

    /** MP 桥是否在场（切片引入 mybatis+id 时应接管 ASSIGN_ID） */
    private final boolean mybatisBridgePresent;

    /**
     * @param idService                 ID 门面
     * @param identifierGeneratorProvider MP IdentifierGenerator Provider
     */
    public PlatformIdController(ScorpioIdService idService,
            ObjectProvider<com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator>
                    identifierGeneratorProvider) {
        this.idService = idService;
        Object bridge = identifierGeneratorProvider.getIfAvailable();
        this.mybatisBridgePresent = bridge != null
                && bridge.getClass().getName()
                .equals("com.lvpb.scorpio.framework.id.mybatis.ScorpioIdentifierGenerator");
    }

    /**
     * 返回雪花主键、格式化样例与桥状态。
     *
     * @param seq 样例序号（仅演示 SequenceFormatter，非持久规则）
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "42") long seq) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("nextId", idService.nextId());
        body.put("formattedSample", SequenceFormatter.format("PO", seq, 6));
        body.put("assignIdBridge", mybatisBridgePresent);
        return ActionResult.success(body);
    }
}
