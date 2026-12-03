package com.lvpb.scorpio.framework.open.web;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import com.lvpb.scorpio.framework.open.config.ScorpioOpenProperties;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放声明登记表（28 号 Q3/Q7——装配期扫描收集 + 请求级命中判定 + 白名单贡献）
 *
 * <p><b>三职责</b>：①启动扫全部 Handler 的 @OpenApi（类/方法级，方法级参数胜出）
 * 解析 MVC 路径模式 →②请求级判定"是否开放调用"并供静态注解参数合成 →③实现
 * {@link ExcludePathContributor} 把命中路径贡献给 auth 白名单第四级（免登录校验
 * ≠免防线）。</p>
 *
 * <p><b>方法级胜出合成</b>：类级标注+方法级标注 → 方法级参数覆盖（逐参数取
 * 方法级非缺省值……注解无法区分"显式写缺省值"与"没写"——简化裁决：方法级
 * 标注存在即以方法级整体为准（四参数全取方法级），类级只兜底无方法级标注的方法。
 * 裁决理由：注解参数显式性优先于合成巧妙性——声明者自己写全。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OpenApiRegistry implements ExcludePathContributor, SmartInitializingSingleton {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final ScorpioOpenProperties properties;
    private final ApplicationContext applicationContext;

    /**
     * MVC 路径模式 → 静态注解参数（启动收集，运行只读）
     */
    private final Map<String, OpenApi> annotationPatterns = new LinkedHashMap<>();

    /**
     * 构造注入。
     *
     * @param properties          配置面（paths 声明辅通道）
     * @param applicationContext  应用上下文（HandlerMethod 扫描源）
     */
    public OpenApiRegistry(ScorpioOpenProperties properties, ApplicationContext applicationContext) {
        this.properties = properties;
        this.applicationContext = applicationContext;
    }

    /**
     * 启动期扫描收集（protection preRegisterAnnotations 姿势——bean 定义级反射）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 类型解析（bean 名在 SB 版本间漂移——SB4 的 WebMvcAutoConfiguration 不再
        // 以 requestMappingHandlerMapping 名注册；类型面稳定）
        RequestMappingHandlerMapping mapping = applicationContext.getBeansOfType(
                RequestMappingHandlerMapping.class).values().stream()
                .findFirst()
                .orElse(null);
        if (ObjectUtil.isNull(mapping)) {
            log.warn("[scorpio][open] RequestMappingHandlerMapping 缺席——@OpenApi 扫描跳过（非 web 环境）");
            return;
        }
        mapping.getHandlerMethods().forEach((info, handlerMethod) -> {
            OpenApi methodLevel = findAnnotation(handlerMethod);
            if (ObjectUtil.isNull(methodLevel)) {
                return;
            }
            info.getPatternValues().forEach(pattern -> annotationPatterns.put(pattern, methodLevel));
        });
        log.info("[scorpio][open] 声明登记完成（@OpenApi 方法: {} 个模式 | 配置路径: {} 条）",
                annotationPatterns.size(), properties.getPaths().size());
    }

    /**
     * 请求级开放判定（注解命中或配置路径命中——两者之一即开放调用）。
     *
     * @param uri 归一化路径（contextPath 已剥——归 open Filter 责任）
     * @return true 开放调用（进编排链）
     */
    public boolean isOpen(String uri) {
        return ObjectUtil.isNotNull(annotationOf(uri)) || matchesConfiguredPath(uri);
    }

    /**
     * 命中的静态注解参数。
     *
     * @param uri 归一化路径
     * @return @OpenApi 参数；null=注解未命中（paths-only 命中由 resolver 合成缺省全防线）
     */
    public @Nullable OpenApi annotationOf(String uri) {
        for (Map.Entry<String, OpenApi> entry : annotationPatterns.entrySet()) {
            if (MATCHER.match(entry.getKey(), uri)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 配置路径声明的开放命中。
     *
     * @param uri 归一化路径
     * @return true 配置路径命中
     */
    public boolean matchesConfiguredPath(String uri) {
        for (String pattern : properties.getPaths()) {
            if (MATCHER.match(pattern, uri)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 白名单第四级贡献（auth——@OpenApi 命中的全部模式；契约：免登录≠免防线）。
     *
     * @return 贡献路径模式
     */
    @Override
    public List<String> excludePaths() {
        return new ArrayList<>(annotationPatterns.keySet());
    }

    private @Nullable OpenApi findAnnotation(HandlerMethod handlerMethod) {
        Method method = handlerMethod.getMethod();
        OpenApi methodLevel = AnnotatedElementUtils.findMergedAnnotation(method, OpenApi.class);
        if (ObjectUtil.isNotNull(methodLevel)) {
            return methodLevel;
        }
        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), OpenApi.class);
    }

}
