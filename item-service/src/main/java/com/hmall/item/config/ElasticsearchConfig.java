package com.hmall.item.config;

import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ElasticsearchConfig {

    @Bean(destroyMethod = "close")
    public RestHighLevelClient restHighLevelClient(
            @Value("${hm.es.host:http://127.0.0.1:9200}") String host) {
        return new RestHighLevelClient(
                RestClient.builder(HttpHost.create(host))
                        .setRequestConfigCallback(config -> config
                                .setConnectTimeout(3000)
                                .setSocketTimeout(5000))
        );
    }
}
