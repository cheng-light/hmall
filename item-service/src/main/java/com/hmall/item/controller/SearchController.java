package com.hmall.item.controller;

import cn.hutool.core.util.StrUtil;
import com.hmall.api.dto.ItemDTO;
import com.hmall.common.domain.PageDTO;
import com.hmall.common.exception.BizIllegalException;
import com.hmall.item.domain.query.ItemPageQuery;
import com.hmall.item.service.ISearchService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Api(tags = "搜索相关接口")
@RestController
@RequestMapping("/search")
@RequiredArgsConstructor
public class SearchController {

    private final ISearchService searchService;

    @Value("${hm.es.init-token:}")
    private String initToken;

    @ApiOperation("搜索商品")
    @GetMapping("/list")
    public PageDTO<ItemDTO> search(ItemPageQuery query) {
        return searchService.search(query);
    }

    @ApiOperation("获取品牌、分类过滤项")
    @PostMapping("/filters")
    public Map<String, List<String>> filters(@RequestBody(required = false) ItemPageQuery query) {
        return searchService.filters(query == null ? new ItemPageQuery() : query);
    }

    @ApiOperation("搜索自动补全")
    @GetMapping("/suggestion")
    public List<String> suggestion(@RequestParam(value = "key", defaultValue = "") String key) {
        return searchService.suggest(key);
    }

    @ApiOperation("全量重建商品索引")
    @PostMapping("/init")
    public Map<String, Object> init(@RequestParam(value = "force", defaultValue = "false") boolean force,
                                    @RequestHeader(value = "X-Init-Token", required = false) String token) {
        if (StrUtil.isNotBlank(initToken) && !initToken.equals(token)) {
            throw new BizIllegalException("无权限执行索引重建");
        }
        return searchService.initIndex(force);
    }
}
