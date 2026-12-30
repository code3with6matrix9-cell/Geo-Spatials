package com.remosens.geospatials.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(OutputCaptureExtension.class)
class ApiRequestLoggingFilterTest {

    @Test
    void requestLogRedactsDynamicIdentifiersAndDoesNotLogOrigin(CapturedOutput output) throws Exception {
        ApiRequestLoggingFilter filter = new ApiRequestLoggingFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(
                "/api/v1/admin/map/locations/LEARNER/00000000-0000-0000-0000-000000000001/verification");
        request.setMethod("POST");
        request.addHeader("Origin", "https://private-member@example.invalid");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> { };

        filter.doFilter(request, response, chain);

        assertFalse(output.getOut().contains("00000000-0000-0000-0000-000000000001"));
        assertFalse(output.getOut().contains("private-member@example.invalid"));
    }
}
