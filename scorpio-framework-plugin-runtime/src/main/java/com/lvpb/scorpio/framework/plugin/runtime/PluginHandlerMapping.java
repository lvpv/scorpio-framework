package com.lvpb.scorpio.framework.plugin.runtime;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 把 {@code /plugin/{pluginId}/**} 交给插件子上下文里的控制器。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public class PluginHandlerMapping implements HandlerMapping, Ordered {

    private final PluginRequestRouter router;

    /**
     * @param router 路径解析
     */
    public PluginHandlerMapping(PluginRequestRouter router) {
        this.router = router;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @return 结果
     */
    @Override
    public @Nullable HandlerExecutionChain getHandler(HttpServletRequest request) {
        PluginRequestRouter.Route route = router.resolve(pathOf(request));
        if (Objects.isNull(route) || route.processMode() || Objects.isNull(route.instance())) {
            return null;
        }
        HandlerMethod method = PluginHandlerLookup.find(route.instance().context(), route.subPath(), request.getMethod());
        if (Objects.isNull(method)) {
            return null;
        }
        return new HandlerExecutionChain(method);
    }

    /**
     * 返回顺序。数值越小越先执行。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getOrder() {
        return -1;
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (Objects.nonNull(contextPath) && !contextPath.isEmpty() && Objects.nonNull(uri) && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (Objects.isNull(uri) || uri.isEmpty()) {
            return "/";
        }
        return uri;
    }
}
