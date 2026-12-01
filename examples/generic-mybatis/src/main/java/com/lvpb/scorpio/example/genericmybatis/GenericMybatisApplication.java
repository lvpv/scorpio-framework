package com.lvpb.scorpio.example.genericmybatis;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 通用 mybatis 示例入口。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootApplication
@MapperScan("com.lvpb.scorpio.example.genericmybatis")
public class GenericMybatisApplication {

    public static void main(String[] args) {
        SpringApplication.run(GenericMybatisApplication.class, args);
    }
}
