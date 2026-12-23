package com.flights42.aiserver.hotels;

import java.util.List;

import com.flights42.aiserver.flights.CityAliases;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class HotelTools {

    public record HotelList(String city, List<Hotel> hotels) {
    }

    @Tool(description = "Returns three hotel options for the given city. Each hotel has a different star rating (3, 4 and 5 stars).")
    public HotelList findHotels(@ToolParam(description = "The city to search hotels for.") String city) {
        return new HotelList(city, findHotelsForCity(city));
    }

    /**
     * Mock data: the same three hotels in every city. The canonical city name
     * keeps them consistent with the flight data (e.g. "Vienna" -> "Wien").
     */
    public static List<Hotel> findHotelsForCity(String city) {
        var name = CityAliases.canonical(city);
        return List.of(
                new Hotel("budget-hotel", "Budget Hotel " + name, 3, "/assets/hotels/biz-hotel.svg", name),
                new Hotel("biz-hotel", "Biz Hotel " + name, 4, "/assets/hotels/skyline-suites.svg", name),
                new Hotel("grand-palace", "Grand Palace " + name, 5, "/assets/hotels/grand-palace.svg", name));
    }
}
