package org.learning.service;

import org.learning.dbEntity.Station;
import org.learning.dbEntity.Train;
import org.learning.model.BookingCategory;
import org.learning.model.TrainSeatAvailability;

import java.util.Date;
import java.util.List;
import java.util.UUID;

public interface SearchService {

    List<Train> getTrainBetweenStations(UUID fromStation, UUID toStation, Date journeyDate, BookingCategory bookingCategory);

    List<Station> getAllStations(String prefix);

    List<TrainSeatAvailability> getTrainAvailability(UUID trainId, Date journeyDate, UUID fromStation, UUID toStation);
}
