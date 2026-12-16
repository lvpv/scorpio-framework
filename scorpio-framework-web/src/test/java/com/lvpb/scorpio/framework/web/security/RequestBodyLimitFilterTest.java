package com.lvpb.scorpio.framework.web.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

class RequestBodyLimitFilterTest {

    @Test
    void contentLengthOverLimitReturns413() throws Exception {
        RequestBodyLimitFilter filter = new RequestBodyLimitFilter(DataSize.ofBytes(10));
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        StringWriter body = new StringWriter();
        when(request.getContentType()).thenReturn("application/json");
        when(request.getContentLengthLong()).thenReturn(100L);
        when(response.getWriter()).thenReturn(new PrintWriter(body));

        filter.doFilter(request, response, chain);

        verify(response).setStatus(413);
        assertThat(body.toString()).contains("请求体");
        verify(chain, org.mockito.Mockito.never()).doFilter(request, response);
    }
}
