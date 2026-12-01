package com.lvpb.scorpio.example.genericweb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 通用项目示例：仅依赖 web。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootApplication
public class GenericWebApplication {

    public static void main(String[] args) {
        SpringApplication.run(GenericWebApplication.class, args);
    }
}
