package com.lvpb.scorpio.framework.open.web;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import com.lvpb.scorpio.framework.open.config.ScorpioOpenProperties;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.policy.OpenResolved;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.PathContainer;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 开放声明登记表（启动扫描 + 请求期按 HandlerMethod 命中）。
 *
 * <p>键是 HTTP 方法 + Spring 路径模式。请求期用
 * {@link RequestMappingHandlerMapping#getHandler} 解析 HandlerMethod 再读
 * {@link OpenApi}，不用 Ant 把 {@code {var}} 当字面量。配置 {@code paths}
 * 走 PathPattern，禁止 {@code /**}。</p>
 *
 * <p>免登录规则经 {@link OpenWhitelistPublisher} 交出。没有发布口（无 auth）时只登记，
 * 不贡献白名单。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class OpenApiRegistry {

    private final ScorpioOpenProperties properties;
    private final ApplicationContext applicationContext;
    private final ObjectProvider<OpenWhitelistPublisher> publishers;

    private volatile boolean collected;
    private List<Declaration> declarations = List.of();
    private List<PathPattern> configured = List.of();
    private List<RequestMappingHandlerMapping> mappings = List.of();

    /**
     * 构造注入。
     *
     * @param properties         配置面
     * @param applicationContext Handler 扫描源
     * @param publishers         免登录发布口（可空）
     */
    public OpenApiRegistry(ScorpioOpenProperties properties, ApplicationContext applicationContext,
                           ObjectProvider<OpenWhitelistPublisher> publishers) {
        this.properties = properties;
        this.applicationContext = applicationContext;
        this.publishers = publishers;
    }

    /**
     * 启动扫描（幂等）。路径含 {@code /**}、重复路径、免签兼幂等时失败。
     */
    public void collect() {
        if (collected) {
            return;
        }
        synchronized (this) {
            if (collected) {
                return;
            }
            List<PathPattern> paths = compileConfiguredPaths();
            List<RequestMappingHandlerMapping> handlerMappings = new ArrayList<>(
                    applicationContext.getBeansOfType(RequestMappingHandlerMapping.class).values());
            List<Declaration> found = new ArrayList<>();
            List<OpenWhitelistRule> rules = new ArrayList<>();
            for (RequestMappingHandlerMapping mapping : handlerMappings) {
                mapping.getHandlerMethods().forEach((info, handlerMethod) ->
                        collectHandler(info, handlerMethod, found, rules));
            }
            for (PathPattern path : paths) {
                rules.add(new OpenWhitelistRule("*", path.getPatternString()));
            }
            this.configured = List.copyOf(paths);
            this.declarations = List.copyOf(found);
            this.mappings = List.copyOf(handlerMappings);
            this.collected = true;
            publishers.orderedStream().forEach(publisher -> publisher.publish(List.copyOf(rules)));
            log.info("[scorpio][open] 声明登记完成（@OpenApi 方法: {} 个 | 配置路径: {} 条 | 免登录规则: {} 条）",
                    declarations.size(), configured.size(), rules.size());
        }
    }

    /**
     * 是否存在验签、限流或幂等路由（这些路由启动时必须有 Redis）。
     *
     * @return true 需要 Redis
     */
    public boolean requiresRedis() {
        if (!configured.isEmpty()) {
            return true;
        }
        for (Declaration declaration : declarations) {
            OpenResolved baseline = OpenResolved.ofBaseline(declaration.annotation());
            if (baseline.sign() || baseline.rateLimit() || baseline.idempotent()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 请求期开放命中。先注解（方法 + 模式），再配置路径。
     *
     * @param request 当前请求
     * @return 命中；非开放为 null
     */
    public @Nullable OpenMatch resolve(HttpServletRequest request) {
        String requestPath = OpenRequestPaths.lookup(request);
        OpenMatch annotated = matchAnnotated(request, requestPath);
        if (Objects.nonNull(annotated)) {
            return annotated;
        }
        String configuredPattern = matchConfigured(requestPath);
        if (Objects.isNull(configuredPattern)) {
            return null;
        }
        return new OpenMatch(request.getMethod().toUpperCase(Locale.ROOT),
                configuredPattern, requestPath, null);
    }

    private void collectHandler(RequestMappingInfo info, HandlerMethod handlerMethod,
                                List<Declaration> found, List<OpenWhitelistRule> rules) {
        OpenApi annotation = findAnnotation(handlerMethod);
        if (Objects.isNull(annotation)) {
            return;
        }
        if (!annotation.sign() && annotation.idempotent()) {
            throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID,
                    "免签不能与幂等同时开启: " + handlerMethod.getMethod().getName());
        }
        Set<String> methods = new LinkedHashSet<>();
        if (info.getMethodsCondition().getMethods().isEmpty()) {
            methods.add("*");
        } else {
            info.getMethodsCondition().getMethods().forEach(method -> methods.add(method.name()));
        }
        for (String pattern : info.getPatternValues()) {
            rejectDoubleStar(pattern);
            for (String method : methods) {
                found.add(new Declaration(method, pattern, annotation));
                rules.add(new OpenWhitelistRule(method, pattern));
            }
        }
    }

    private List<PathPattern> compileConfiguredPaths() {
        PathPatternParser parser = new PathPatternParser();
        List<PathPattern> compiled = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : properties.getPaths()) {
            if ((!StringUtils.hasText(raw))) {
                throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID, "scorpio.open.paths 含空路径");
            }
            rejectDoubleStar(raw);
            if (!seen.add(raw)) {
                throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID, "scorpio.open.paths 重复: " + raw);
            }
            try {
                compiled.add(parser.parse(raw));
            } catch (RuntimeException ex) {
                throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID,
                        "scorpio.open.paths 无法解析: " + raw);
            }
        }
        return compiled;
    }

    private static void rejectDoubleStar(String pattern) {
        if (pattern.contains("/**")) {
            throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID, "开放路径禁止 /**: " + pattern);
        }
    }

    private @Nullable OpenMatch matchAnnotated(HttpServletRequest request, String requestPath) {
        for (RequestMappingHandlerMapping mapping : mappings) {
            try {
                HandlerExecutionChain chain = mapping.getHandler(request);
                if (Objects.isNull(chain) || !(chain.getHandler() instanceof HandlerMethod handlerMethod)) {
                    continue;
                }
                OpenApi annotation = findAnnotation(handlerMethod);
                if (Objects.isNull(annotation)) {
                    continue;
                }
                return new OpenMatch(request.getMethod().toUpperCase(Locale.ROOT),
                        patternOf(request, requestPath), requestPath, annotation);
            } catch (Exception ignored) {
                // 该方法不匹配，或这条 mapping 不认这个路径
            }
        }
        return null;
    }

    private static String patternOf(HttpServletRequest request, String requestPath) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (Objects.isNull(pattern) || (!StringUtils.hasText(pattern.toString()))) {
            return requestPath;
        }
        return pattern.toString();
    }

    private @Nullable String matchConfigured(String requestPath) {
        if (configured.isEmpty()) {
            return null;
        }
        PathContainer container = PathContainer.parsePath(requestPath);
        for (PathPattern pattern : configured) {
            if (pattern.matches(container)) {
                return pattern.getPatternString();
            }
        }
        return null;
    }

    private static @Nullable OpenApi findAnnotation(HandlerMethod handlerMethod) {
        Method method = handlerMethod.getMethod();
        OpenApi methodLevel = AnnotatedElementUtils.findMergedAnnotation(method, OpenApi.class);
        if (Objects.nonNull(methodLevel)) {
            return methodLevel;
        }
        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), OpenApi.class);
    }

    private record Declaration(String method, String pattern, OpenApi annotation) {
    }
}
