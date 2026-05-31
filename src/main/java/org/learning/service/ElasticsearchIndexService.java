package org.learning.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.CreateIndexResponse;
import org.learning.util.DataSourceUtil;
import org.learning.util.ElasticsearchUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.io.StringReader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class ElasticsearchIndexService {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchIndexService.class);
    private static final String STATIONS_INDEX = "stations";
    private static final String TRAINS_INDEX = "trains";

    @PostConstruct
    public void init() {
        try {
            createIndexes();
            indexStations();
            indexTrains();
            log.info("Elasticsearch indexing complete");
        } catch (Exception e) {
            log.warn("Elasticsearch indexing failed (ES might not be available): {}", e.getMessage());
        }
    }

    private void createIndexes() throws Exception {
        ElasticsearchClient client = ElasticsearchUtil.getClient();

        if (!client.indices().exists(r -> r.index(STATIONS_INDEX)).value()) {
            String stationsMapping = """
                    {
                        "settings": {
                            "analysis": {
                                "analyzer": {
                                    "autocomplete_analyzer": {
                                        "type": "custom",
                                        "tokenizer": "autocomplete_tokenizer",
                                        "filter": ["lowercase"]
                                    }
                                },
                                "tokenizer": {
                                    "autocomplete_tokenizer": {
                                        "type": "edge_ngram",
                                        "min_gram": 1,
                                        "max_gram": 20,
                                        "token_chars": ["letter", "digit"]
                                    }
                                }
                            }
                        },
                        "mappings": {
                            "properties": {
                                "id": { "type": "keyword" },
                                "name": {
                                    "type": "text",
                                    "fields": {
                                        "autocomplete": {
                                            "type": "text",
                                            "analyzer": "autocomplete_analyzer",
                                            "search_analyzer": "standard"
                                        }
                                    }
                                },
                                "stationCode": {
                                    "type": "keyword",
                                    "fields": {
                                        "autocomplete": {
                                            "type": "text",
                                            "analyzer": "autocomplete_analyzer",
                                            "search_analyzer": "standard"
                                        }
                                    }
                                }
                            }
                        }
                    }
                    """;
            client.indices().create(r -> r.index(STATIONS_INDEX).withJson(new StringReader(stationsMapping)));
            log.info("Created stations index");
        }

        if (!client.indices().exists(r -> r.index(TRAINS_INDEX)).value()) {
            String trainsMapping = """
                    {
                        "mappings": {
                            "properties": {
                                "id": { "type": "keyword" },
                                "name": { "type": "text" },
                                "trainNumberUp": { "type": "integer" },
                                "trainNumberDown": { "type": "integer" },
                                "effectiveFrom": { "type": "date" },
                                "effectiveTo": { "type": "date" },
                                "stations": {
                                    "type": "nested",
                                    "properties": {
                                        "stationId": { "type": "keyword" },
                                        "stationOrder": { "type": "integer" },
                                        "runsMon": { "type": "boolean" },
                                        "runsTue": { "type": "boolean" },
                                        "runsWed": { "type": "boolean" },
                                        "runsThu": { "type": "boolean" },
                                        "runsFri": { "type": "boolean" },
                                        "runsSat": { "type": "boolean" },
                                        "runsSun": { "type": "boolean" }
                                    }
                                }
                            }
                        }
                    }
                    """;
            client.indices().create(r -> r.index(TRAINS_INDEX).withJson(new StringReader(trainsMapping)));
            log.info("Created trains index");
        }
    }

    private void indexStations() throws Exception {
        ElasticsearchClient client = ElasticsearchUtil.getClient();

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT id, name, station_code FROM station");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                String id = rs.getObject("id", UUID.class).toString();
                Map<String, Object> doc = new HashMap<>();
                doc.put("id", id);
                doc.put("name", rs.getString("name"));
                doc.put("stationCode", rs.getString("station_code"));

                client.index(r -> r.index(STATIONS_INDEX).id(id).document(doc));
            }
        }
        log.info("Indexed all stations");
    }

    private void indexTrains() throws Exception {
        ElasticsearchClient client = ElasticsearchUtil.getClient();

        String trainSql = "SELECT id, name, train_number_up, train_number_down, effective_from, effective_to FROM train";
        String stationTrainSql = """
                SELECT station_id, station_order, runs_mon, runs_tue, runs_wed, runs_thu, runs_fri, runs_sat, runs_sun
                FROM station_train WHERE train_id = ? ORDER BY station_order
                """;

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement trainPs = conn.prepareStatement(trainSql);
             ResultSet trainRs = trainPs.executeQuery()) {

            while (trainRs.next()) {
                String trainId = trainRs.getObject("id", UUID.class).toString();

                Map<String, Object> doc = new HashMap<>();
                doc.put("id", trainId);
                doc.put("name", trainRs.getString("name"));
                doc.put("trainNumberUp", trainRs.getInt("train_number_up"));
                doc.put("trainNumberDown", trainRs.getInt("train_number_down"));
                if (trainRs.getDate("effective_from") != null) {
                    doc.put("effectiveFrom", trainRs.getDate("effective_from").toString());
                }
                if (trainRs.getDate("effective_to") != null) {
                    doc.put("effectiveTo", trainRs.getDate("effective_to").toString());
                }

                List<Map<String, Object>> stations = new ArrayList<>();
                try (PreparedStatement stPs = conn.prepareStatement(stationTrainSql)) {
                    stPs.setObject(1, UUID.fromString(trainId));
                    try (ResultSet stRs = stPs.executeQuery()) {
                        while (stRs.next()) {
                            Map<String, Object> station = new HashMap<>();
                            station.put("stationId", stRs.getObject("station_id", UUID.class).toString());
                            station.put("stationOrder", stRs.getInt("station_order"));
                            station.put("runsMon", stRs.getBoolean("runs_mon"));
                            station.put("runsTue", stRs.getBoolean("runs_tue"));
                            station.put("runsWed", stRs.getBoolean("runs_wed"));
                            station.put("runsThu", stRs.getBoolean("runs_thu"));
                            station.put("runsFri", stRs.getBoolean("runs_fri"));
                            station.put("runsSat", stRs.getBoolean("runs_sat"));
                            station.put("runsSun", stRs.getBoolean("runs_sun"));
                            stations.add(station);
                        }
                    }
                }
                doc.put("stations", stations);

                client.index(r -> r.index(TRAINS_INDEX).id(trainId).document(doc));
            }
        }
        log.info("Indexed all trains");
    }
}
