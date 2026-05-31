package org.learning.util;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public final class ElasticsearchUtil {

    private static final ElasticsearchClient CLIENT;

    static {
        RestClient restClient = RestClient.builder(new HttpHost("localhost", 9200, "http")).build();
        RestClientTransport transport = new RestClientTransport(restClient, new JacksonJsonpMapper());
        CLIENT = new ElasticsearchClient(transport);
    }

    private ElasticsearchUtil() {
    }

    public static ElasticsearchClient getClient() {
        return CLIENT;
    }
}
