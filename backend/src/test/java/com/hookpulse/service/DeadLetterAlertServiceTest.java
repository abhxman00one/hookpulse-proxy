package com.hookpulse.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeadLetterAlertServiceTest {

    @Test
    void doesNothingWhenWebhookUrlIsBlank() {
        OkHttpClient client = mock(OkHttpClient.class);
        TargetUrlValidator validator = mock(TargetUrlValidator.class);
        DeadLetterAlertService service = new DeadLetterAlertService(client, new ObjectMapper(), validator, "");

        service.notifyDeadLetter(UUID.randomUUID(), "stripe", 5, 500, "Target returned HTTP 500");

        verify(client, never()).newCall(any());
        verify(validator, never()).validate(anyString());
    }

    @Test
    void postsSlackAndDiscordCompatibleAlertWhenConfigured() throws Exception {
        OkHttpClient client = mock(OkHttpClient.class);
        Call call = mock(Call.class);
        TargetUrlValidator validator = mock(TargetUrlValidator.class);

        when(client.newCall(any(Request.class))).thenAnswer(inv -> {
            Request req = inv.getArgument(0);
            when(call.execute()).thenReturn(new Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create("ok", MediaType.get("text/plain")))
                    .build());
            return call;
        });

        DeadLetterAlertService service = new DeadLetterAlertService(
                client,
                new ObjectMapper(),
                validator,
                "https://hooks.slack.com/services/T00/B00/XXX"
        );

        service.notifyDeadLetter(UUID.randomUUID(), "stripe", 5, 500, "Target returned HTTP 500");

        verify(validator).validate("https://hooks.slack.com/services/T00/B00/XXX");
        verify(client).newCall(any(Request.class));
        verify(call).execute();
    }
}
