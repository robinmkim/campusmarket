package com.example.campusmarket.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import java.io.IOException;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class JacksonConfig {

    /** PostgreSQL text cannot hold U+0000; refuse it as bad input instead of failing with a 500 at insert time. */
    @Bean
    Jackson2ObjectMapperBuilderCustomizer rejectNulCharacters() {
        return builder -> builder.deserializerByType(String.class, new StringDeserializer() {
            @Override
            public String deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                String s = super.deserialize(p, ctx);
                if (s != null && s.indexOf('\0') >= 0) {
                    ctx.reportInputMismatch(String.class, "NUL characters are not allowed");
                }
                return s;
            }
        });
    }
}
