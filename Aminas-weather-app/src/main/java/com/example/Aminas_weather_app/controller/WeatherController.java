package com.example.Aminas_weather_app.controller;


import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@Controller
public class WeatherController {

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/check")
    public String checkZip(@RequestParam String zip, Model model) {
        // Validate ZIP format
        if (!zip.matches("\\d{5}")) {
            model.addAttribute("error", "Invalid ZIP format! Must be 5 digits.");
            return "index";
        }

        // Convert ZIP → lat/lon using Zippopotam.us API
        String zipApiUrl = "http://api.zippopotam.us/us/" + zip;
        RestTemplate restTemplate = new RestTemplate();

        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(zipApiUrl, Map.class);
            Map<String, Object> body = response.getBody();
            if (body == null || body.get("places") == null) {
                model.addAttribute("error", "ZIP code not found!");
                return "index";
            }

            Map<String, String> place = ((java.util.List<Map<String, String>>) body.get("places")).get(0);
            String lat = place.get("latitude");
            String lon = place.get("longitude");

            // Call Open-Meteo API
            String weatherApiUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat +
                                   "&longitude=" + lon + "&hourly=temperature_2m,weathercode&current_weather=true";

            ResponseEntity<Map> weatherResponse = restTemplate.getForEntity(weatherApiUrl, Map.class);
            Map<String, Object> weatherData = weatherResponse.getBody();

            model.addAttribute("zip", zip);
            model.addAttribute("data", weatherData.get("current_weather"));
            model.addAttribute("fromCache", false); // optional caching

            return "result";

        } catch (Exception e) {
            model.addAttribute("error", "Unable to fetch data. Please try again.");
            return "index";
        }
    }
}
