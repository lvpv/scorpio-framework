package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginResult;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台登录探针：业务端点 + AuthFacade；用户/验证码数据不在 L1。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/auth")
public class PlatformAuthController {

    /** 登录门面 */
    private final AuthFacade authFacade;

    /**
     * @param authFacade 登录门面
     */
    public PlatformAuthController(AuthFacade authFacade) {
        this.authFacade = authFacade;
    }

    /**
     * 密码登录（平台侧编排入口示意）。
     *
     * @param body username/password
     * @return token 等
     */
    @PostMapping("/login")
    public ActionResult<LoginResult> login(@RequestBody Map<String, String> body) {
        return ActionResult.success(authFacade.login(body.get("username"), body.get("password")));
    }
}
