package com.hmall.item.domain.doc;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmall.api.dto.ItemDTO;
import com.hmall.item.domain.po.Item;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Map;

@Data
public class ItemDoc {

    private Long id;
    private String name;
    private Integer price;
    private Integer stock;
    private String image;
    private String category;
    private String brand;
    private Map<String, Object> spec;
    private Integer sold;
    private Integer commentCount;
    private Boolean isAD;
    private Integer status;
    private Long createTime;
    private Long updateTime;

    public static ItemDoc of(Item item) {
        ItemDoc doc = new ItemDoc();
        doc.setId(item.getId());
        doc.setName(item.getName());
        doc.setPrice(item.getPrice());
        doc.setStock(item.getStock());
        doc.setImage(item.getImage());
        doc.setCategory(item.getCategory());
        doc.setBrand(item.getBrand());
        doc.setSpec(parseSpec(item.getSpec()));
        doc.setSold(item.getSold());
        doc.setCommentCount(item.getCommentCount());
        doc.setIsAD(item.getIsAD());
        doc.setStatus(item.getStatus());
        doc.setCreateTime(toEpoch(item.getCreateTime()));
        doc.setUpdateTime(toEpoch(item.getUpdateTime()));
        return doc;
    }

    public static ItemDoc fromJson(String json) {
        JSONObject obj = JSONUtil.parseObj(json);
        ItemDoc doc = new ItemDoc();
        doc.setId(obj.getLong("id"));
        doc.setName(obj.getStr("name"));
        doc.setPrice(obj.getInt("price"));
        doc.setStock(obj.getInt("stock"));
        doc.setImage(obj.getStr("image"));
        doc.setCategory(obj.getStr("category"));
        doc.setBrand(obj.getStr("brand"));
        JSONObject specObj = obj.getJSONObject("spec");
        doc.setSpec(specObj == null ? Collections.emptyMap() : specObj);
        doc.setSold(obj.getInt("sold"));
        doc.setCommentCount(obj.getInt("commentCount"));
        doc.setIsAD(obj.getBool("isAD"));
        doc.setStatus(obj.getInt("status"));
        doc.setCreateTime(obj.getLong("createTime"));
        doc.setUpdateTime(obj.getLong("updateTime"));
        return doc;
    }

    public ItemDTO toDTO() {
        ItemDTO dto = new ItemDTO();
        dto.setId(id);
        dto.setName(name);
        dto.setPrice(price);
        dto.setStock(stock);
        dto.setImage(image);
        dto.setCategory(category);
        dto.setBrand(brand);
        dto.setSpec(spec == null ? null : JSONUtil.toJsonStr(spec));
        dto.setSold(sold);
        dto.setCommentCount(commentCount);
        dto.setIsAD(isAD);
        dto.setStatus(status);
        return dto;
    }

    private static Map<String, Object> parseSpec(String json) {
        if (StrUtil.isBlank(json)) {
            return Collections.emptyMap();
        }
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private static Long toEpoch(LocalDateTime time) {
        return time == null ? null : time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
