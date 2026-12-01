package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.trans.annotation.Translate;
import com.lvpb.scorpio.framework.trans.annotation.TranslateField;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 trans 探针：DisplayNameProvider 回填展示名。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/trans")
public class PlatformTransController {

    private final TranslationService translationService;

    public PlatformTransController(TranslationService translationService) {
        this.translationService = translationService;
    }

    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        SliceOrderVo vo = new SliceOrderVo("u-slice");
        translationService.translate(vo);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", vo.getUserId());
        body.put("userName", vo.getUserName());
        body.put("ok", "SliceUser".equals(vo.getUserName()));
        return ActionResult.success(body);
    }

    /**
     * 切片订单展示 VO。
     */
    @Translate
    public static class SliceOrderVo {

        @TranslateField(type = TransConstants.TYPE_USER)
        private String userId;

        private String userName;

        public SliceOrderVo(String userId) {
            this.userId = userId;
        }

        public String getUserId() {
            return userId;
        }

        public String getUserName() {
            return userName;
        }

        public void setUserName(String userName) {
            this.userName = userName;
        }
    }
}
