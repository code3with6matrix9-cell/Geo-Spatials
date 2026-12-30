package com.remosens.geospatials.exception;

import com.remosens.geospatials.exception.v2.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExceptionAdviceCoexistenceTest {

    @Test
    void legacyAndV2AdviceBeansCoexistWithDistinctNames() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext()) {
            context.register(
                    com.remosens.geospatials.exception.GlobalExceptionHandler.class,
                    GlobalExceptionHandler.class
            );
            context.refresh();

            assertTrue(context.containsBean("globalExceptionHandler"));
            assertTrue(context.containsBean("v2GlobalExceptionHandler"));
            assertEquals(
                    1,
                    context.getBeansOfType(
                            com.remosens.geospatials.exception.GlobalExceptionHandler.class
                    ).size()
            );
            assertEquals(
                    1,
                    context.getBeansOfType(GlobalExceptionHandler.class).size()
            );
        }
    }
}
