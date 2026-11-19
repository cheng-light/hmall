package com.hmall.trade.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmall.api.client.CartClient;
import com.hmall.api.client.ItemClient;
import com.hmall.api.dto.ItemDTO;
import com.hmall.api.dto.OrderDetailDTO;
import com.hmall.common.domain.mq.MultiDelayMessage;
import com.hmall.common.exception.BadRequestException;
import com.hmall.common.utils.UserContext;
import com.hmall.trade.domain.dto.OrderFormDTO;
import com.hmall.trade.domain.po.Order;
import com.hmall.trade.domain.po.OrderDetail;
import com.hmall.trade.mapper.OrderMapper;
import com.hmall.trade.mq.OrderDelayMessageSender;
import com.hmall.trade.service.IOrderDetailService;
import com.hmall.trade.service.IOrderService;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements IOrderService {

    private final ItemClient itemClient;
    private final CartClient cartClient;
    private final IOrderDetailService detailService;
    private final OrderDelayMessageSender orderDelayMessageSender;

    @Value("${hm.order.timeout-delays:10,20,30,45,60,90,120,300,600,900,1200,1500,1800}")
    private List<Long> orderTimeoutDelays;

    @Override
    @GlobalTransactional
    @Transactional
    public Long createOrder(OrderFormDTO orderFormDTO) {
        // 1.订单数据
        Order order = new Order();
        List<OrderDetailDTO> detailDTOS = orderFormDTO.getDetails();
        Map<Long, Integer> itemNumMap = detailDTOS.stream()
                .collect(Collectors.toMap(OrderDetailDTO::getItemId, OrderDetailDTO::getNum));
        Set<Long> itemIds = itemNumMap.keySet();
        // 2.远程查询商品
        List<ItemDTO> items = itemClient.queryItemByIds(itemIds);
        if (items == null || items.size() < itemIds.size()) {
            throw new BadRequestException("商品不存在");
        }
        int total = 0;
        for (ItemDTO item : items) {
            total += item.getPrice() * itemNumMap.get(item.getId());
        }
        order.setTotalFee(total);
        order.setPaymentType(orderFormDTO.getPaymentType());
        order.setUserId(UserContext.getUser());
        order.setStatus(1);
        save(order);

        // 3.保存订单详情
        List<OrderDetail> details = buildDetails(order.getId(), items, itemNumMap);
        detailService.saveBatch(details);

        // 4.远程扣减库存（Seata 分支事务，失败则全局回滚）
        itemClient.deductStock(detailDTOS);

        // 5.远程清理购物车（Seata 分支事务，失败则全局回滚）
        cartClient.deleteCartItemByIds(itemIds);

        // 6.事务提交后发送首条延迟消息，用于超时检查
        Long orderId = order.getId();
        Long[] delayMillis = orderTimeoutDelays.stream().map(second -> second * 1000L).toArray(Long[]::new);
        MultiDelayMessage<Long> delayMessage = MultiDelayMessage.of(orderId, delayMillis);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    orderDelayMessageSender.send(delayMessage);
                }
            });
        } else {
            orderDelayMessageSender.send(delayMessage);
        }
        return orderId;
    }

    @Override
    public boolean markOrderPaySuccess(Long orderId) {
        return lambdaUpdate()
                .set(Order::getStatus, 2)
                .set(Order::getPayTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 1)
                .update();
    }

    @Override
    @GlobalTransactional
    @Transactional
    public void cancelOrder(Long orderId) {
        // 条件更新做幂等：只有未支付订单才能取消
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, 5)
                .set(Order::getCloseTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 1)
                .update();
        if (!updated) {
            log.info("订单已支付或已关闭，跳过取消，orderId={}", orderId);
            return;
        }
        List<OrderDetailDTO> items = detailService.lambdaQuery()
                .eq(OrderDetail::getOrderId, orderId)
                .list()
                .stream()
                .map(detail -> new OrderDetailDTO().setItemId(detail.getItemId()).setNum(detail.getNum()))
                .collect(Collectors.toList());
        if (!items.isEmpty()) {
            itemClient.restoreStock(items);
        }
        log.info("订单已取消并恢复库存，orderId={}", orderId);
    }

    private List<OrderDetail> buildDetails(Long orderId, List<ItemDTO> items, Map<Long, Integer> numMap) {
        List<OrderDetail> details = new ArrayList<>(items.size());
        for (ItemDTO item : items) {
            OrderDetail detail = new OrderDetail();
            detail.setName(item.getName());
            detail.setSpec(item.getSpec());
            detail.setPrice(item.getPrice());
            detail.setNum(numMap.get(item.getId()));
            detail.setItemId(item.getId());
            detail.setImage(item.getImage());
            detail.setOrderId(orderId);
            details.add(detail);
        }
        return details;
    }
}
