package com.hookpulse.config;

import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class HttpClientConfig {

    @Bean
    public OkHttpClient okHttpClient(
            @Value("${hookpulse.http.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${hookpulse.http.read-timeout-ms:15000}") long readTimeoutMs,
            @Value("${hookpulse.http.write-timeout-ms:15000}") long writeTimeoutMs
    ) {
        return new OkHttpClient.Builder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .writeTimeout(Duration.ofMillis(writeTimeoutMs))
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }
}
