package weather_aggregator.config.http;

import lombok.RequiredArgsConstructor;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class RestClientFactory {

    private final RestClient.Builder builder;

    public RestClient create(
            URI baseUrl,
            Duration connectTimeout,
            Duration readTimeout
    ) {

        Objects.requireNonNull(
                baseUrl,
                "Base URL must not be null"
        );

        validateTimeout(
                connectTimeout,
                "Connect timeout"
        );

        validateTimeout(
                readTimeout,
                "Read timeout"
        );

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(readTimeout);

        return builder.clone()
                .baseUrl(baseUrl.toString())
                .requestFactory(requestFactory)
                .build();
    }

    private void validateTimeout(
            Duration timeout,
            String parameterName
    ) {

        Objects.requireNonNull(
                timeout,
                parameterName + " must not be null"
        );

        if (timeout.isNegative() || timeout.isZero()) {

            throw new IllegalArgumentException(
                    parameterName + " must be positive"
            );
        }
    }
}