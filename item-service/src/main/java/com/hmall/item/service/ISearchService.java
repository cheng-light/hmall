package com.hmall.item.service;

import com.hmall.api.dto.ItemDTO;
import com.hmall.common.domain.PageDTO;
import com.hmall.item.domain.po.Item;
import com.hmall.item.domain.query.ItemPageQuery;

import java.util.List;
import java.util.Map;

public interface ISearchService {

    PageDTO<ItemDTO> search(ItemPageQuery query);

    Map<String, List<String>> filters(ItemPageQuery query);

    List<String> suggest(String key);

    Map<String, Object> initIndex(boolean force);

    void saveItem(Item item);

    void deleteItem(Long id);
}
