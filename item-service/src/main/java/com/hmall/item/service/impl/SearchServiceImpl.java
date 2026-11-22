package com.hmall.item.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.hmall.api.dto.ItemDTO;
import com.hmall.common.domain.PageDTO;
import com.hmall.common.exception.BizIllegalException;
import com.hmall.item.domain.doc.ItemDoc;
import com.hmall.item.domain.po.Item;
import com.hmall.item.domain.query.ItemPageQuery;
import com.hmall.item.service.IItemService;
import com.hmall.item.service.ISearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.ElasticsearchStatusException;
import org.elasticsearch.action.admin.indices.delete.DeleteIndexRequest;
import org.elasticsearch.action.admin.indices.refresh.RefreshRequest;
import org.elasticsearch.action.admin.indices.settings.put.UpdateSettingsRequest;
import org.elasticsearch.action.bulk.BulkItemResponse;
import org.elasticsearch.action.bulk.BulkRequest;
import org.elasticsearch.action.bulk.BulkResponse;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.core.CountRequest;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.common.settings.Settings;
import org.elasticsearch.common.xcontent.XContentType;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.MultiMatchQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.index.query.RangeQueryBuilder;
import org.elasticsearch.rest.RestStatus;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.aggregations.AggregationBuilders;
import org.elasticsearch.search.aggregations.bucket.terms.Terms;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.elasticsearch.search.sort.SortBuilders;
import org.elasticsearch.search.sort.SortOrder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchServiceImpl implements ISearchService {

    private static final String INDEX = "items";
    private static final int BATCH_SIZE = 1000;
    private static final int MAX_RESULT_WINDOW = 100000;
    private static final int MAX_PAGE_SIZE = 100;
    private static final AtomicBoolean INIT_RUNNING = new AtomicBoolean(false);
    private static final String MAPPING_JSON = loadMapping();

    private final RestHighLevelClient client;
    private final IItemService itemService;

    @Override
    public PageDTO<ItemDTO> search(ItemPageQuery query) {
        int pageNo = query.getPageNo() == null || query.getPageNo() < 1 ? 1 : query.getPageNo();
        int pageSize = query.getPageSize() == null ? 20 : Math.min(Math.max(query.getPageSize(), 1), MAX_PAGE_SIZE);
        long from = (long) (pageNo - 1) * pageSize;

        SearchSourceBuilder source = new SearchSourceBuilder()
                .query(buildQuery(query, null))
                .trackTotalHits(true)
                .highlighter(new HighlightBuilder()
                        .field("name")
                        .preTags("<em>")
                        .postTags("</em>")
                        .numOfFragments(0)
                        .encoder("html"));

        try {
            // 深分页保护：超过 max_result_window 只返回总数
            if (from + pageSize > MAX_RESULT_WINDOW) {
                source.size(0);
                SearchResponse response = client.search(new SearchRequest(INDEX).source(source), RequestOptions.DEFAULT);
                long total = response.getHits().getTotalHits().value;
                return PageDTO.empty(total, pages(total, pageSize));
            }
            source.from((int) from).size(pageSize);
            applySort(source, query);

            SearchResponse response = client.search(new SearchRequest(INDEX).source(source), RequestOptions.DEFAULT);
            long total = response.getHits().getTotalHits().value;

            List<ItemDTO> list = new ArrayList<>(response.getHits().getHits().length);
            for (SearchHit hit : response.getHits().getHits()) {
                ItemDoc doc = ItemDoc.fromJson(hit.getSourceAsString());
                ItemDTO dto = doc.toDTO();
                HighlightField nameHighlight = hit.getHighlightFields().get("name");
                if (nameHighlight != null && nameHighlight.getFragments().length > 0) {
                    dto.setName(nameHighlight.getFragments()[0].string());
                }
                list.add(dto);
            }
            return new PageDTO<>(total, pages(total, pageSize), list);
        } catch (IOException e) {
            throw new BizIllegalException("搜索服务异常", e);
        }
    }

    @Override
    public Map<String, List<String>> filters(ItemPageQuery query) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        result.put("category", facet(query, "category", 20, "category"));
        result.put("brand", facet(query, "brand", 200, "brand"));
        return result;
    }

    @Override
    public List<String> suggest(String key) {
        if (StrUtil.isBlank(key)) {
            return Collections.emptyList();
        }
        String keyword = key.trim();
        if (keyword.length() > 50) {
            keyword = keyword.substring(0, 50);
        }
        SearchSourceBuilder source = new SearchSourceBuilder()
                .size(20)
                .fetchSource(new String[]{"name"}, null)
                .query(QueryBuilders.boolQuery()
                        .must(QueryBuilders.matchPhrasePrefixQuery("name", keyword)
                                .analyzer("ik_smart")
                                .maxExpansions(50))
                        .filter(QueryBuilders.termQuery("status", 1)));
        try {
            SearchResponse response = client.search(new SearchRequest(INDEX).source(source), RequestOptions.DEFAULT);
            LinkedHashSet<String> names = new LinkedHashSet<>();
            for (SearchHit hit : response.getHits().getHits()) {
                Object name = hit.getSourceAsMap().get("name");
                if (name != null && StrUtil.isNotBlank(name.toString())) {
                    names.add(name.toString());
                }
                if (names.size() >= 10) {
                    break;
                }
            }
            return new ArrayList<>(names);
        } catch (IOException e) {
            throw new BizIllegalException("自动补全失败", e);
        }
    }

    @Override
    public Map<String, Object> initIndex(boolean force) {
        if (!INIT_RUNNING.compareAndSet(false, true)) {
            throw new BizIllegalException("索引重建正在进行中，请稍后");
        }
        long start = System.currentTimeMillis();
        long total = 0;
        long indexed = 0;
        long failed = 0;
        boolean created = false;
        try {
            boolean exists = client.indices().exists(new GetIndexRequest(INDEX), RequestOptions.DEFAULT);
            if (exists && !force) {
                long count = client.count(new CountRequest(INDEX), RequestOptions.DEFAULT).getCount();
                return result(count, count, 0, 0, start);
            }
            if (exists) {
                try {
                    client.indices().delete(new DeleteIndexRequest(INDEX), RequestOptions.DEFAULT);
                } catch (ElasticsearchStatusException e) {
                    if (e.status() != RestStatus.NOT_FOUND) {
                        throw e;
                    }
                }
            }
            client.indices().create(new CreateIndexRequest(INDEX)
                    .source(MAPPING_JSON, XContentType.JSON), RequestOptions.DEFAULT);
            created = true;
            client.indices().putSettings(new UpdateSettingsRequest(INDEX)
                    .settings(Settings.builder().put("index.refresh_interval", "-1")), RequestOptions.DEFAULT);

            long lastId = 0L;
            while (true) {
                List<Item> batch = itemService.lambdaQuery()
                        .gt(Item::getId, lastId)
                        .orderByAsc(Item::getId)
                        .last("LIMIT " + BATCH_SIZE)
                        .list();
                if (batch.isEmpty()) {
                    break;
                }
                BulkRequest bulk = new BulkRequest();
                for (Item item : batch) {
                    bulk.add(new IndexRequest(INDEX)
                            .id(String.valueOf(item.getId()))
                            .source(JSONUtil.toJsonStr(ItemDoc.of(item)), XContentType.JSON));
                    lastId = item.getId();
                }
                BulkResponse response = client.bulk(bulk, RequestOptions.DEFAULT);
                for (BulkItemResponse itemResponse : response.getItems()) {
                    if (itemResponse.isFailed()) {
                        failed++;
                        log.error("ES 批量写入失败 id={}, {}", itemResponse.getId(), itemResponse.getFailureMessage());
                    } else {
                        indexed++;
                    }
                }
                total += batch.size();
                if (batch.size() < BATCH_SIZE) {
                    break;
                }
            }
        } catch (IOException e) {
            throw new BizIllegalException("ES 索引初始化失败", e);
        } finally {
            if (created) {
                try {
                    client.indices().putSettings(new UpdateSettingsRequest(INDEX)
                            .settings(Settings.builder().put("index.refresh_interval", "1s")), RequestOptions.DEFAULT);
                    client.indices().refresh(new RefreshRequest(INDEX), RequestOptions.DEFAULT);
                } catch (Exception e) {
                    log.error("恢复 refresh_interval 失败", e);
                }
            }
            INIT_RUNNING.set(false);
        }
        return result(total, indexed, failed, System.currentTimeMillis() - start, start);
    }

    @Override
    public void saveItem(Item item) {
        try {
            client.index(new IndexRequest(INDEX)
                    .id(String.valueOf(item.getId()))
                    .source(JSONUtil.toJsonStr(ItemDoc.of(item)), XContentType.JSON),
                    RequestOptions.DEFAULT);
        } catch (IOException e) {
            throw new BizIllegalException("ES 写入商品失败", e);
        }
    }

    @Override
    public void deleteItem(Long id) {
        try {
            client.delete(new DeleteRequest(INDEX, String.valueOf(id)), RequestOptions.DEFAULT);
        } catch (ElasticsearchStatusException e) {
            if (e.status() != RestStatus.NOT_FOUND) {
                throw new BizIllegalException("ES 删除商品失败", e);
            }
        } catch (IOException e) {
            throw new BizIllegalException("ES 删除商品失败", e);
        }
    }

    private List<String> facet(ItemPageQuery query, String field, int size, String excludeFacet) {
        SearchSourceBuilder source = new SearchSourceBuilder()
                .size(0)
                .query(buildQuery(query, excludeFacet))
                .aggregation(AggregationBuilders.terms(field).field(field).size(size));
        try {
            SearchResponse response = client.search(new SearchRequest(INDEX).source(source), RequestOptions.DEFAULT);
            Terms terms = response.getAggregations().get(field);
            List<String> keys = new ArrayList<>();
            if (terms != null) {
                for (Terms.Bucket bucket : terms.getBuckets()) {
                    keys.add(bucket.getKeyAsString());
                }
            }
            return keys;
        } catch (IOException e) {
            throw new BizIllegalException("获取过滤项失败", e);
        }
    }

    private BoolQueryBuilder buildQuery(ItemPageQuery query, String excludeFacet) {
        BoolQueryBuilder bool = QueryBuilders.boolQuery();
        if (StrUtil.isNotBlank(query.getKey())) {
            bool.must(QueryBuilders.multiMatchQuery(query.getKey().trim(), "name", "category")
                    .type(MultiMatchQueryBuilder.Type.BEST_FIELDS));
        }
        bool.filter(QueryBuilders.termQuery("status", 1));
        if (!"brand".equals(excludeFacet) && StrUtil.isNotBlank(query.getBrand())) {
            bool.filter(QueryBuilders.termQuery("brand", query.getBrand()));
        }
        if (!"category".equals(excludeFacet) && StrUtil.isNotBlank(query.getCategory())) {
            bool.filter(QueryBuilders.termQuery("category", query.getCategory()));
        }
        if (query.getMinPrice() != null || query.getMaxPrice() != null) {
            RangeQueryBuilder range = QueryBuilders.rangeQuery("price");
            if (query.getMinPrice() != null) {
                range.gte(query.getMinPrice());
            }
            if (query.getMaxPrice() != null) {
                range.lte(query.getMaxPrice());
            }
            bool.filter(range);
        }
        return bool;
    }

    private void applySort(SearchSourceBuilder source, ItemPageQuery query) {
        SortOrder order = Boolean.FALSE.equals(query.getIsAsc()) ? SortOrder.DESC : SortOrder.ASC;
        String sortBy = query.getSortBy();
        if ("sold".equals(sortBy)) {
            source.sort(SortBuilders.fieldSort("sold").order(order));
        } else if ("price".equals(sortBy)) {
            source.sort(SortBuilders.fieldSort("price").order(order));
        } else {
            if (StrUtil.isNotBlank(query.getKey())) {
                source.sort(SortBuilders.scoreSort().order(SortOrder.DESC));
            }
            source.sort(SortBuilders.fieldSort("updateTime").order(SortOrder.DESC));
        }
        source.sort(SortBuilders.fieldSort("id").order(SortOrder.ASC));
    }

    private long pages(long total, int pageSize) {
        return total == 0 ? 0 : (total + pageSize - 1) / pageSize;
    }

    private Map<String, Object> result(long total, long indexed, long failed, long took, long start) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("index", INDEX);
        map.put("total", total);
        map.put("indexed", indexed);
        map.put("failed", failed);
        map.put("tookMs", took > 0 || start == 0 ? took : System.currentTimeMillis() - start);
        return map;
    }

    private static String loadMapping() {
        try {
            ClassPathResource resource = new ClassPathResource("es/item-mapping.json");
            return StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("加载 es/item-mapping.json 失败", e);
        }
    }
}
