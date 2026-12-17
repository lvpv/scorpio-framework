package com.lvpb.scorpio.framework.id.mybatis;

import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import org.jspecify.annotations.Nullable;

/**
 * MP 桥（@TableId(ASSIGN_ID) 全局接管）。
 *
 * <p><b>与 cosid-mybatis 的分工</b>：本桥管<b>主键</b>
 * （MP ASSIGN_ID 通道）；业务单号 String 字段归 @CosId 注解 + 拦截器通道
 * （业务按需自引 cosid-mybatis——两轨职责不同可共存）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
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

    /**
     * 生成下一个长整型主键。不读取实体字段。
     *
     * @param entity 实体，可为 null
     * @return 主键
     */
    @Override
    public Number nextId(@Nullable Object entity) {
        return idService.nextId();
    }
}