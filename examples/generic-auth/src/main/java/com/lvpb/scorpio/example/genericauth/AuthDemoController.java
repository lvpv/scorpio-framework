package com.lvpb.scorpio.example.genericauth;

import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginResult;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 演示登录端点（业务侧；auth 模块本身零端点）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/auth")
public class AuthDemoController {

    /** 登录门面 */
    private final AuthFacade authFacade;

    /**
     * @param authFacade 登录门面
     */
    public AuthDemoController(AuthFacade authFacade) {
        this.authFacade = authFacade;
    }

    /**
     * 密码登录。
     *
     * @param body username/password
     * @return token 等信息
     */
    @PostMapping("/login")
    public ActionResult<LoginResult> login(@RequestBody Map<String, String> body) {
        return ActionResult.success(authFacade.login(body.get("username"), body.get("password")));
    }
}
