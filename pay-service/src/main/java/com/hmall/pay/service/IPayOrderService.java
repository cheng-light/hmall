package com.hmall.pay.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmall.pay.domain.dto.PayApplyDTO;
import com.hmall.pay.domain.dto.PayOrderFormDTO;
import com.hmall.pay.domain.po.PayOrder;

public interface IPayOrderService extends IService<PayOrder> {

    String applyPayOrder(PayApplyDTO applyDTO, Long userId);

    void tryPayOrderByBalance(PayOrderFormDTO payOrderFormDTO);

    PayOrder queryByBizOrderNo(Long bizOrderNo);
}
