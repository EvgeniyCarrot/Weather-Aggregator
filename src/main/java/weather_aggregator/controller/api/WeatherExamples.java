package weather_aggregator.controller.api;

final class WeatherExamples {

    private WeatherExamples() {
    }

    static final String PROVIDER = """
            {
              "city": "Berlin",
              "country": "Germany",
              "temperature": 5.2,
              "feelsLike": 2.1,
              "humidity": 78,
              "windSpeed": 3.5,
              "provider": "OPEN_METEO",
              "observedAt": "2026-12-15T08:00:00Z",
              "cache": {
                "origin": "PROVIDER",
                "cached": false,
                "stale": false
              }
            }
            """;

    static final String CACHE = """
            {
              "city": "Berlin",
              "country": "Germany",
              "temperature": 5.2,
              "feelsLike": 2.1,
              "humidity": 78,
              "windSpeed": 3.5,
              "provider": "OPEN_METEO",
              "observedAt": "2026-12-15T08:00:00Z",
              "cache": {
                "origin": "CACHE",
                "cached": true,
                "stale": false
              }
            }
            """;

    static final String STALE_CACHE = """
            {
              "city": "Berlin",
              "country": "Germany",
              "temperature": 5.2,
              "feelsLike": 2.1,
              "humidity": 78,
              "windSpeed": 3.5,
              "provider": "OPEN_WEATHER",
              "observedAt": "2026-12-15T06:00:00Z",
              "cache": {
                "origin": "STALE_CACHE",
                "cached": true,
                "stale": true
              }
            }
            """;

    static final String MISSING_REQUEST_PARAMETER = """
            {
              "title": "Bad Request",
              "status": 400,
              "detail": "Required request parameter 'city' is missing",
              "instance": "/api/v1/weather",
              "errorCode": "MISSING_REQUEST_PARAMETER"
            }
            """;

    static final String VALIDATION_FAILED = """
            {
              "title": "Bad Request",
              "status": 400,
              "detail": "Request parameter validation failed",
              "instance": "/api/v1/weather",
              "errorCode": "VALIDATION_FAILED",
              "errors": [
                {
                  "parameter": "city",
                  "message": "City name must contain between 2 and 100 characters"
                }
              ]
            }
            """;

    static final String INVALID_CITY = """
            {
              "title": "Bad Request",
              "status": 400,
              "detail": "City name must contain between 2 and 100 characters",
              "instance": "/api/v1/weather",
              "errorCode": "INVALID_CITY"
            }
            """;

    static final String CITY_NOT_FOUND = """
            {
              "title": "Not Found",
              "status": 404,
              "detail": "City 'UnknownCity' was not found",
              "instance": "/api/v1/weather",
              "errorCode": "CITY_NOT_FOUND"
            }
            """;

    static final String INTERNAL_SERVER_ERROR = """
            {
              "title": "Internal Server Error",
              "status": 500,
              "detail": "An unexpected internal error occurred",
              "instance": "/api/v1/weather",
              "errorCode": "INTERNAL_SERVER_ERROR"
            }
            """;

    static final String PROVIDER_UNAVAILABLE = """
            {
              "title": "Service Unavailable",
              "status": 503,
              "detail": "Weather data is temporarily unavailable",
              "instance": "/api/v1/weather",
              "errorCode": "PROVIDER_UNAVAILABLE"
            }
            """;
}