package com.lvpb.scorpio.framework.auth.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * sa-token 异常转译器（17 号规格异常映射补全，2026-10-31 example-auth 实测回填）
 *
 * <p><b>缺陷背景：</b>SaInterceptor 挂载修复生效后，注解鉴权/globalCheck 抛的
 * sa-token 异常族（NotLoginException/NotPermissionException/NotRoleException）
 * <b>不属于 scorpio BusinessException 体系</b>——GlobalExceptionHandler 无
 * 对应@ExceptionHandler 分支，落 Exception 兜底成 500 INTERNAL（错误归类）。
 * 本 Advice 转译为同值同义的协议级响应。优先级高于全局 Exception 兜底，
 * 否则未登录会被先匹配成 500。</p>
 * <table border="1">
 *   <tr><th>sa-token 异常</th><th>HTTP</th><th>body 码</th></tr>
 *   <tr><td>NotLoginException</td><td>401</td><td>UNAUTHORIZED 10000002001</td></tr>
 *   <tr><td>NotPermissionException</td><td>403</td><td>FORBIDDEN 10000002003</td></tr>
 *   <tr><td>NotRoleException</td><td>403</td><td>FORBIDDEN 10000002003</td></tr>
 * </table>
 *
 * <p>与 GlobalExceptionHandler 的 BusinessException 分支纪律一致
 * （协议级码同值同义，禁止 200+401 错位态）。</p>
 *
 * @author lvpb
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SaTokenExceptionAdvice {

    /**
     * 未登录（token 无效/缺失/过期）→ 401。
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ActionResult<Object>> handleNotLogin(@NonNull NotLoginException ex) {
        log.warn("[scorpio] 认证未通过（sa-token）: type={}, {}", ex.getType(), ex.getMessage());
        // 场景值透传（v1.3 P0——not-login-scene 官方精读：七场景前端处置不同，
        // 一刀切 UNAUTHORIZED 丢失"该重新登录"vs"你在别处被顶"的区分度）：
        // 协议码不变（10000002001 + 401），message 场景化 + data 携带 scene 供前端分流
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ActionResult.build(CoreExceptionCode.UNAUTHORIZED.code(),
                        sceneMessageOf(ex.getType()), java.util.Map.of("scene", sceneNameOf(ex.getType()))));
    }

    /**
     * 场景值 → 前端可读消息（官方场景值语义）。
     */
    private String sceneMessageOf(String type) {
        if (NotLoginException.NOT_TOKEN.equals(type)) {
            return "未能读取到有效 token";
        }
        if (NotLoginException.INVALID_TOKEN.equals(type)) {
            return "token 无效";
        }
        if (NotLoginException.TOKEN_TIMEOUT.equals(type)) {
            return "token 已过期";
        }
        if (NotLoginException.BE_REPLACED.equals(type)) {
            return "已在其他设备登录，本设备被顶下线";
        }
        if (NotLoginException.KICK_OUT.equals(type)) {
            return "已被管理员踢下线";
        }
        if (NotLoginException.TOKEN_FREEZE.equals(type)) {
            return "长期未操作，会话已冻结";
        }
        if (NotLoginException.NO_PREFIX.equals(type)) {
            return "未按照指定前缀提交 token";
        }
        return "当前会话未登录";
    }

    /**
     * 场景值 → 机器可读标识（前端 switch 分流用）。
     */
    private String sceneNameOf(String type) {
        if (NotLoginException.NOT_TOKEN.equals(type)) {
            return "NOT_TOKEN";
        }
        if (NotLoginException.INVALID_TOKEN.equals(type)) {
            return "INVALID_TOKEN";
        }
        if (NotLoginException.TOKEN_TIMEOUT.equals(type)) {
            return "TOKEN_TIMEOUT";
        }
        if (NotLoginException.BE_REPLACED.equals(type)) {
            return "BE_REPLACED";
        }
        if (NotLoginException.KICK_OUT.equals(type)) {
            return "KICK_OUT";
        }
        if (NotLoginException.TOKEN_FREEZE.equals(type)) {
            return "TOKEN_FREEZE";
        }
        if (NotLoginException.NO_PREFIX.equals(type)) {
            return "NO_PREFIX";
        }
        return "UNKNOWN";
    }

    /**
     * 无权限（@SaCheckPermission 失败）→ 403。
     */
    @ExceptionHandler(NotPermissionException.class)
    public ResponseEntity<ActionResult<Object>> handleNotPermission(@NonNull NotPermissionException ex) {
        log.warn("[scorpio] 权限校验未通过（sa-token）: code={}", ex.getPermission());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ActionResult.error(CoreExceptionCode.FORBIDDEN));
    }

    /**
     * 无角色（@SaCheckRole 失败）→ 403。
     */
    @ExceptionHandler(NotRoleException.class)
    public ResponseEntity<ActionResult<Object>> handleNotRole(@NonNull NotRoleException ex) {
        log.warn("[scorpio] 角色校验未通过（sa-token）: role={}", ex.getRole());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ActionResult.error(CoreExceptionCode.FORBIDDEN));
    }
}
