package io.github.kevin.shellforge;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("io.github.kevin.shellforge.mapper")
public class ShellForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShellForgeApplication.class, args);
    }

}
