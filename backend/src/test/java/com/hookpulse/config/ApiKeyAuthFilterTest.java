package com.hookpulse.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeyAuthFilterTest {

    @Test
    void allowsAllRequestsWhenApiKeyIsNotConfigured() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/routes");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void leavesIngestEndpointPublicWhenApiKeyIsConfigured() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/ingest/stripe");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void allowsCorsPreflightWithoutApiKey() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/events");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void rejectsMissingApiKeyOnApiEndpoint() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getContentAsString()).contains("Invalid or missing API key");
    }

    @Test
    void rejectsWrongApiKeyOnApiEndpoint() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events");
        request.addHeader("X-API-Key", "wrong-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void acceptsValidXApiKeyHeader() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/routes");
        request.addHeader("X-API-Key", "secret-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void acceptsValidBearerTokenHeader() throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter("secret-key");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/events/123/replay");
        request.addHeader("Authorization", "Bearer secret-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }
}
