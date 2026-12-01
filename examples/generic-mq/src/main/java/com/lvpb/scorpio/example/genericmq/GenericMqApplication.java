package com.lvpb.scorpio.example.genericmq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 通用 mq 示例入口。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootApplication
public class GenericMqApplication {

    /**
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(GenericMqApplication.class, args);
    }
}
