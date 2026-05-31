package org.learning.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.learning.dbEntity.Station;
import org.learning.dbEntity.Train;
import org.learning.util.ElasticsearchUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class ElasticsearchSearchService {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSearchService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    public List<Station> searchStations(String prefix) {
        ElasticsearchClient client = ElasticsearchUtil.getClient();
        List<Station> stations = new ArrayList<>();

        try {
            SearchResponse<Map> response = client.search(s -> s
                    .index("stations")
                    .query(q -> q
                            .multiMatch(m -> m
                                    .query(prefix)
                                    .fields("name.autocomplete", "stationCode.autocomplete")
                            )
                    )
                    .size(20),
                    Map.class
            );

            for (Hit<Map> hit : response.hits().hits()) {
                Map<String, Object> source = hit.source();
                Station station = new Station();
                station.setStationId(UUID.fromString((String) source.get("id")));
                station.setName((String) source.get("name"));
                station.setStationCode((String) source.get("stationCode"));
                stations.add(station);
            }
        } catch (Exception e) {
            log.error("Elasticsearch station search failed for prefix={}", prefix, e);
            throw new RuntimeException("ES search failed", e);
        }

        return stations;
    }

    public List<Train> searchTrains(UUID fromStationId, UUID toStationId, LocalDate journeyDate) {
        ElasticsearchClient client = ElasticsearchUtil.getClient();
        List<Train> trains = new ArrayList<>();
        String dayField = getDayField(journeyDate);

        try {
            SearchResponse<Map> response = client.search(s -> s
                    .index("trains")
                    .query(q -> q
                            .bool(b -> b
                                    .must(m -> m
                                            .nested(n -> n
                                                    .path("stations")
                                                    .query(nq -> nq
                                                            .bool(nb -> nb
                                                                    .must(nm -> nm.term(t -> t.field("stations.stationId").value(fromStationId.toString())))
                                                                    .must(nm -> nm.term(t -> t.field("stations." + dayField).value(true)))
                                                            )
                                                    )
                                            )
                                    )
                                    .must(m -> m
                                            .nested(n -> n
                                                    .path("stations")
                                                    .query(nq -> nq
                                                            .term(t -> t.field("stations.stationId").value(toStationId.toString()))
                                                    )
                                            )
                                    )
                            )
                    )
                    .size(50),
                    Map.class
            );

            for (Hit<Map> hit : response.hits().hits()) {
                Map<String, Object> source = hit.source();
                Train train = mapToTrain(source, fromStationId, toStationId);
                if (train != null) {
                    trains.add(train);
                }
            }
        } catch (Exception e) {
            log.error("Elasticsearch train search failed for from={}, to={}", fromStationId, toStationId, e);
            throw new RuntimeException("ES search failed", e);
        }

        return trains;
    }

    private Train mapToTrain(Map<String, Object> source, UUID fromStationId, UUID toStationId) {
        List<Map<String, Object>> stations = (List<Map<String, Object>>) source.get("stations");
        if (stations == null) return null;

        int fromOrder = -1;
        int toOrder = -1;
        for (Map<String, Object> st : stations) {
            String stId = (String) st.get("stationId");
            if (stId.equals(fromStationId.toString())) fromOrder = (int) st.get("stationOrder");
            if (stId.equals(toStationId.toString())) toOrder = (int) st.get("stationOrder");
        }

        if (fromOrder < 0 || toOrder < 0 || fromOrder >= toOrder) return null;

        Train train = new Train();
        train.setId(UUID.fromString((String) source.get("id")));
        train.setName((String) source.get("name"));
        train.setTrainNumberUp((int) source.get("trainNumberUp"));
        train.setTrainNumberDown((int) source.get("trainNumberDown"));
        if (source.get("effectiveFrom") != null) {
            train.setEffectiveFrom(LocalDate.parse((String) source.get("effectiveFrom")));
        }
        if (source.get("effectiveTo") != null) {
            train.setEffectiveTo(LocalDate.parse((String) source.get("effectiveTo")));
        }

        return train;
    }

    private String getDayField(LocalDate date) {
        return switch (date.getDayOfWeek()) {
            case MONDAY -> "runsMon";
            case TUESDAY -> "runsTue";
            case WEDNESDAY -> "runsWed";
            case THURSDAY -> "runsThu";
            case FRIDAY -> "runsFri";
            case SATURDAY -> "runsSat";
            case SUNDAY -> "runsSun";
        };
    }
}
