package com.knowsphere.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowsphere.common.ApiError;
import com.knowsphere.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Writes the standard error body for failures that occur before a controller runs (401/403). */
@Component
public class JsonErrorWriter {
    private final ObjectMapper mapper;

    public JsonErrorWriter(ObjectMapper mapper) { this.mapper = mapper; }

    public void write(HttpServletResponse res, int status, String code, String message) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getOutputStream(), ApiError.of(code, message, MDC.get(RequestIdFilter.MDC_KEY)));
    }
}
