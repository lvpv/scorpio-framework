package com.lvpb.scorpio.example.generictenant;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 通用 tenant FIELD 示例入口。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootApplication
@MapperScan("com.lvpb.scorpio.example.generictenant")
public class GenericTenantApplication {

    /**
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(GenericTenantApplication.class, args);
    }
}
