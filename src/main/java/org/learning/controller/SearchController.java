package org.learning.controller;

import org.learning.dbEntity.Station;
import org.learning.dbEntity.Train;
import org.learning.model.BookingCategory;
import org.learning.model.TrainSeatAvailability;
import org.learning.service.SearchService;
import org.learning.service.SearchServiceImpl;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/stations")
    public List<Station> getAllStations(@RequestParam String prefix) {
        return searchService.getAllStations(prefix);
    }

    @GetMapping("/trains")
    public List<Train> getTrainsBetweenStations(
            @RequestParam UUID fromStationId,
            @RequestParam UUID toStationId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date journeyDate,
            @RequestParam String bookingCategory) {
        return searchService.getTrainBetweenStations(fromStationId, toStationId, journeyDate,
                BookingCategory.valueOf(bookingCategory));
    }

    @GetMapping("/availability")
    public List<TrainSeatAvailability> getTrainAvailability(
            @RequestParam UUID trainId,
            @RequestParam UUID fromStationId,
            @RequestParam UUID toStationId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date journeyDate) {

        return searchService.getTrainAvailability(trainId, journeyDate, fromStationId, toStationId);
    }
}
