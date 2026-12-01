package com.lvpb.scorpio.example.genericjob;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 通用 job 示例入口。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootApplication
public class GenericJobApplication {

    /**
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(GenericJobApplication.class, args);
    }
}
