package com.example.Aminas_weather_app.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WeatherService {

    private static final String API_BASE = System.getenv("OPENMETEO_API_BASE");
    private final RestTemplate rest = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final long ttlSeconds = 30 * 60; // 30 min

    public WeatherResult getWeatherByZip(String zip) throws Exception {
        zip = zip.trim();

        // Check cache
        CacheEntry entry = cache.get(zip);
        if (entry != null && Instant.now().getEpochSecond() - entry.timestamp <= ttlSeconds) {
            return new WeatherResult(entry.data, true);
        }

        // Step 1: Get coordinates from Zippopotam.us
        String geoUrl = String.format("https://api.zippopotam.us/us/%s", zip);
        ResponseEntity<String> geoResp = rest.getForEntity(geoUrl, String.class);
        if (!geoResp.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Invalid ZIP code or geo API error");
        }

        JsonNode geoRoot = mapper.readTree(geoResp.getBody());
        JsonNode place = geoRoot.path("places").get(0);
        String city = place.path("place name").asText();
        String state = place.path("state").asText();
        double lat = place.path("latitude").asDouble();
        double lon = place.path("longitude").asDouble();

        // Step 2: Get weather from Open-Meteo
        String weatherUrl = String.format("%s?latitude=%f&longitude=%f&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=auto",
    API_BASE, lat, lon);


        ResponseEntity<String> weatherResp = rest.getForEntity(weatherUrl, String.class);
        if (!weatherResp.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Weather API error");
        }

        JsonNode root = mapper.readTree(weatherResp.getBody());
        JsonNode current = root.path("current_weather");
        double temp = current.path("temperature").asDouble();
        String condition = current.path("weathercode").asText(); // numeric code

        JsonNode daily = root.path("daily");
        double todayMin = daily.path("temperature_2m_min").get(0).asDouble();
        double todayMax = daily.path("temperature_2m_max").get(0).asDouble();

        WeatherData data = new WeatherData(
                city + ", " + state,
                decodeWeatherCode(condition),
                temp,
                todayMin,
                todayMax,
                Instant.now().toString()
        );

        cache.put(zip, new CacheEntry(data, Instant.now().getEpochSecond()));
        return new WeatherResult(data, false);
    }

    private String decodeWeatherCode(String code) {
        switch (code) {
            case "0": return "Clear sky";
            case "1": case "2": case "3": return "Partly cloudy";
            case "45": case "48": return "Foggy";
            case "51": case "53": case "55": return "Drizzle";
            case "61": case "63": case "65": return "Rain";
            case "71": case "73": case "75": return "Snow";
            case "95": return "Thunderstorm";
            default: return "Unknown";
        }
    }

    public static class WeatherData {
        public String location;
        public String description;
        public double temp;
        public double tempMin;
        public double tempMax;
        public String fetchedAt;

        public WeatherData(String location, String description, double temp, double tempMin, double tempMax, String fetchedAt) {
            this.location = location;
            this.description = description;
            this.temp = temp;
            this.tempMin = tempMin;
            this.tempMax = tempMax;
            this.fetchedAt = fetchedAt;
        }
    }

    public static class WeatherResult {
        public WeatherData data;
        public boolean fromCache;
        public WeatherResult(WeatherData data, boolean fromCache) {
            this.data = data; this.fromCache = fromCache;
        }
    }

    private static class CacheEntry {
        final WeatherData data;
        final long timestamp;
        CacheEntry(WeatherData data, long timestamp) {
            this.data = data; this.timestamp = timestamp;
        }
    }
}
