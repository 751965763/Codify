package io.github.kevin.codify.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class JacksonConfigTest {

    @Test
    void registersJackson2ObjectMapperForDomainServices() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(JacksonConfig.class)) {
            ObjectMapper objectMapper = context.getBean(ObjectMapper.class);

            assertThat(objectMapper).isSameAs(context.getBean("jackson2ObjectMapper"));
            assertThat(objectMapper.writeValueAsString(java.util.Map.of("status", "ok")))
                    .isEqualTo("{\"status\":\"ok\"}");
        }
    }
}
