package com.hmall.trade.task;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmall.api.client.PayClient;
import com.hmall.api.dto.PayOrderDTO;
import com.hmall.trade.domain.po.Order;
import com.hmall.trade.service.IOrderService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderStatusCheckTask {

    private static final int PAY_STATUS_SUCCESS = 3;
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 5;

    private final IOrderService orderService;
    private final PayClient payClient;

    /**
     * 兜底：MQ 通知失败时，主动查询支付状态，保证订单最终一致
     * 由 XXL-Job 调度中心触发，cron 在调度中心的任务里配置
     */
    @XxlJob("checkUnpaidOrderHandler")
    public void checkUnpaidOrders() {
        XxlJobHelper.log("开始检查未支付订单");
        LocalDateTime end = LocalDateTime.now().minusSeconds(60);
        LocalDateTime start = LocalDateTime.now().minusMinutes(30);
        for (int pageNo = 1; pageNo <= MAX_PAGES; pageNo++) {
            List<Order> orders = orderService.lambdaQuery()
                    .eq(Order::getStatus, 1)
                    .ge(Order::getCreateTime, start)
                    .le(Order::getCreateTime, end)
                    .orderByAsc(Order::getId)
                    .page(new Page<>(pageNo, PAGE_SIZE))
                    .getRecords();
            if (orders.isEmpty()) {
                return;
            }
            for (Order order : orders) {
                try {
                    PayOrderDTO payOrder = payClient.queryPayOrderByBizOrderNo(order.getId());
                    if (payOrder != null && payOrder.getStatus() != null
                            && payOrder.getStatus() == PAY_STATUS_SUCCESS) {
                        boolean changed = orderService.markOrderPaySuccess(order.getId());
                        log.info("定时任务补偿订单支付状态，orderId={}, changed={}", order.getId(), changed);
                    }
                } catch (Exception e) {
                    log.warn("定时任务查询支付状态失败，orderId={}", order.getId(), e);
                }
            }
            if (orders.size() < PAGE_SIZE) {
                return;
            }
        }
    }
}
