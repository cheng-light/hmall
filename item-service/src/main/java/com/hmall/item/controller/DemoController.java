package com.hmall.item.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 压测演示专用：模拟商品服务处理缓慢，用于 Sentinel 雪崩/线程隔离/限流实验，测完可删除
 */
@RestController
@RequestMapping("/demo")
public class DemoController {

    @GetMapping("/slow")
    public String slow(@RequestParam(defaultValue = "2000") long delay) throws InterruptedException {
        Thread.sleep(delay);
        return "ok";
    }
}
