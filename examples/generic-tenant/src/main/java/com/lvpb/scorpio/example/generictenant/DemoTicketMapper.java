package com.lvpb.scorpio.example.generictenant;

import com.lvpb.scorpio.framework.mybatis.mapper.ScorpioBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 示例工单 Mapper。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Mapper
public interface DemoTicketMapper extends ScorpioBaseMapper<DemoTicket> {
}
