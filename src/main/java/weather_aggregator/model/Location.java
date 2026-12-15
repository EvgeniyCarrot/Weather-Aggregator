package weather_aggregator.model;

public record Location( //Определение локации, для которой мы отдаем погоду
        String city,
        String country,
        double latitude,
        double longitude
) {
}
