package com.lvpb.scorpio.example.genericmybatis;

import com.lvpb.scorpio.framework.mybatis.mapper.ScorpioBaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 示例 Mapper。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Mapper
public interface DemoOrderMapper extends ScorpioBaseMapper<DemoOrder> {
}
