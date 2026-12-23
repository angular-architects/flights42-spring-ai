package com.flights42.aiserver.dashboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mocked hotels, rental cars and weather for the dashboard. The results only
 * depend on the city (and date), so re-rendering a dashboard shows the same data.
 * Prices are in EUR; the images are served from resources/static/images.
 */
final class TravelExtras {

    record HotelOffer(String name, int stars, int pricePerNight, String imagePath) {
    }

    record RentalCar(String category, String model, int pricePerDay, String imagePath) {
    }

    record Weather(String condition, String icon, int temperatureC) {
    }

    private record CarModel(String name, String image) {
    }

    private record CarCategory(String name, int basePrice, List<CarModel> models) {
    }

    private record Condition(String name, String icon) {
    }

    private static final String LOBBY = "/images/hotels/hotel-lobby.webp";
    private static final String LUXURY = "/images/hotels/hotel-luxury.webp";
    private static final String EXTERIOR = "/images/hotels/hotel-exterior.webp";
    private static final String INTERIOR = "/images/hotels/hotel-interior.webp";

    private static final Map<String, List<HotelOffer>> HOTELS_BY_CITY = Map.of(
            "hamburg", List.of(
                    new HotelOffer("Hafenpark Hamburg", 4, 159, LOBBY),
                    new HotelOffer("Hotel Atlantic Kempinski", 5, 289, LUXURY),
                    new HotelOffer("Motel One Alster", 3, 89, EXTERIOR)),
            "london", List.of(
                    new HotelOffer("The Savoy", 5, 449, INTERIOR),
                    new HotelOffer("The Hoxton Shoreditch", 4, 219, LOBBY),
                    new HotelOffer("Premier Inn County Hall", 3, 119, EXTERIOR)),
            "graz", List.of(
                    new HotelOffer("Schloss Eggenberg Boutique", 4, 149, EXTERIOR),
                    new HotelOffer("Hotel Wiesler", 4, 179, LOBBY),
                    new HotelOffer("B&B Hotel Graz", 3, 79, INTERIOR)));

    private static final List<HotelOffer> OTHER_HOTELS = List.of(
            new HotelOffer("Grand Plaza Hotel", 5, 259, LOBBY),
            new HotelOffer("Riverside Boutique", 4, 169, INTERIOR),
            new HotelOffer("City Inn Express", 3, 89, EXTERIOR));

    // Three categories with three models each; the city decides which model you get.
    private static final List<CarCategory> CAR_CATEGORIES = List.of(
            new CarCategory("Compact", 39, List.of(
                    new CarModel("VW Polo", "vw-polo.webp"),
                    new CarModel("Opel Corsa", "opel-corsa.webp"),
                    new CarModel("Renault Clio", "renault-clio.webp"))),
            new CarCategory("Estate", 69, List.of(
                    new CarModel("Skoda Octavia", "skoda-octavia.webp"),
                    new CarModel("VW Passat Variant", "vw-passat-variant.webp"),
                    new CarModel("Ford Mondeo Turnier", "ford-mondeo.webp"))),
            new CarCategory("Premium", 119, List.of(
                    new CarModel("BMW 5", "bmw-5.webp"),
                    new CarModel("Mercedes E-Class", "mercedes-e-class.webp"),
                    new CarModel("Audi A6", "audi-a6.webp"))));

    private static final List<Condition> CONDITIONS = List.of(
            new Condition("Sunny", "☀️"),
            new Condition("Partly cloudy", "⛅"),
            new Condition("Cloudy", "☁️"),
            new Condition("Rain", "🌧️"),
            new Condition("Thunder", "⛈️"));

    private TravelExtras() {
    }

    static List<HotelOffer> searchHotels(String city) {
        var key = city.toLowerCase(Locale.ROOT).strip();
        var seed = seed(key);

        // Unknown cities get the generic hotels, in a different order per city.
        var hotels = new ArrayList<>(HOTELS_BY_CITY.getOrDefault(key, OTHER_HOTELS));
        if (!HOTELS_BY_CITY.containsKey(key)) {
            Collections.rotate(hotels, -(int) (seed % hotels.size()));
        }

        for (var i = 0; i < hotels.size(); i++) {
            var hotel = hotels.get(i);
            var price = hotel.pricePerNight() + (int) ((seed + i * 11) % 25);
            hotels.set(i, new HotelOffer(hotel.name(), hotel.stars(), price, hotel.imagePath()));
        }
        return hotels;
    }

    static List<RentalCar> searchRentalCars(String city) {
        var seed = seed(city.toLowerCase(Locale.ROOT));

        var cars = new ArrayList<RentalCar>();
        for (var i = 0; i < CAR_CATEGORIES.size(); i++) {
            var category = CAR_CATEGORIES.get(i);
            var model = category.models().get((int) ((seed + i) % category.models().size()));
            var price = category.basePrice() + (int) ((seed + i * 7) % 20);
            cars.add(new RentalCar(category.name(), model.name(), price, "/images/cars/" + model.image()));
        }
        return cars;
    }

    static Weather forecast(String city, String day) {
        var seed = seed(city.toLowerCase(Locale.ROOT) + "|" + day);
        var condition = CONDITIONS.get((int) (seed % CONDITIONS.size()));
        return new Weather(condition.name(), condition.icon(), (int) (seed % 25));
    }

    // Java's string hash is the one the original TypeScript version uses.
    private static long seed(String value) {
        return Math.abs((long) value.hashCode());
    }
}
