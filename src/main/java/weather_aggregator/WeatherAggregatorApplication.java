package weather_aggregator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication
public class WeatherAggregatorApplication {

	public static void main(String[] args) {
		SpringApplication.run(
				WeatherAggregatorApplication.class, args
		);
	}
}
