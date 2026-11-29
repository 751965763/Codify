package io.github.kevin.codify;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("io.github.kevin.codify.mapper")
public class CodifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(CodifyApplication.class, args);
    }

}
