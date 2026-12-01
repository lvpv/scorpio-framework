package com.lvpb.scorpio.framework.id.mybatis;

import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import org.jspecify.annotations.Nullable;

/**
 * MP 桥（37 号修订版——@TableId(ASSIGN_ID) 全局接管）。
 *
 * <p><b>接管语义</b>：注册为 mybatis-plus 全局 IdentifierGenerator 后，
 * 实体的 {@code @TableId(type = ASSIGN_ID)} 走 scorpio 雪花（CosId 引擎
 * 多机安全 / 引擎缺席时进程内兜底）——既有 ASSIGN_ID 代码<b>零改动</b>
 * 获得多机安全面（BaseEntity 的"F6-id 消费点"承诺兑现）。</p>
 *
 * <p><b>与 cosid-mybatis 的分工</b>（37 号修订版 D6）：本桥管<b>主键</b>
 * （MP ASSIGN_ID 通道）；业务单号 String 字段归 @CosId 注解 + 拦截器通道
 * （业务按需自引 cosid-mybatis——两轨职责不同可共存）。</p>
 *
 * @author lvpb
 */
public class ScorpioIdentifierGenerator implements com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator {

    private final ScorpioIdService idService;

    /**
     * 构造注入。
     *
     * @param idService ID 门面
     */
    public ScorpioIdentifierGenerator(ScorpioIdService idService) {
        this.idService = idService;
    }

    @Override
    public Number nextId(@Nullable Object entity) {
        return idService.nextId();
    }
}
