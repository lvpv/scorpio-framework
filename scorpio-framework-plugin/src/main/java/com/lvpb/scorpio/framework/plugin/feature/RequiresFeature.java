package com.lvpb.scorpio.framework.plugin.feature;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 功能门禁注解（38 号 Q3——四点门禁的统一声明面）。
 *
 * <p><b>四点覆盖</b>（执行入口枚举完备——HTTP 进来/内部调/定时触发/消息驱动）：
 * ① Controller/HandlerMethod（web 拦截器）② Service 类/方法（AOP 切面
 * ——@annotation 切点：未标注零织入零开销）③ Job 任务（注册期+执行期
 * 双层——job optional）④ MQ 消费者（注册期——mq optional）。</p>
 *
 * <p><b>检查语义</b>（Q3 裁决）：FeatureGate.isEnabled(featureCode) 为
 * false 时拒绝执行（HTTP 403 语义/Service 抛异常/Job 跳过/消费者不注册）。
 * 未标注的方法/类完全不受门禁影响。</p>
 *
 * @author lvpb
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RequiresFeature {

    /**
     * 功能码（须与插件描述的 features 声明或平台内置功能码对应）。
     *
     * @return 功能码
     */
    String value();
}
