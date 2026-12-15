package com.lvpb.scorpio.framework.plugin.runtime;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 把 {@code /plugin/{pluginId}/**} 交给插件子上下文里的控制器。
 */
public class PluginHandlerMapping implements HandlerMapping, Ordered {

    private final PluginRequestRouter router;

    /**
     * @param router 路径解析
     */
    public PluginHandlerMapping(PluginRequestRouter router) {
        this.router = router;
    }

    @Override
    public @Nullable HandlerExecutionChain getHandler(HttpServletRequest request) {
        PluginRequestRouter.Route route = router.resolve(pathOf(request));
        if (route == null || route.processMode() || route.instance() == null) {
            return null;
        }
        HandlerMethod method = PluginHandlerLookup.find(route.instance().context(), route.subPath(), request.getMethod());
        if (method == null) {
            return null;
        }
        return new HandlerExecutionChain(method);
    }

    @Override
    public int getOrder() {
        return -1;
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri != null && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (uri == null || uri.isEmpty()) {
            return "/";
        }
        return uri;
    }
}
