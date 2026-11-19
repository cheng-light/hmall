package com.hmall.api.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@ApiModel(description = "支付单数据传输实体")
public class PayOrderDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @ApiModelProperty("支付单id")
    private Long id;

    @ApiModelProperty("业务订单号")
    private Long bizOrderNo;

    @ApiModelProperty("支付状态，2：支付超时或取消，3：支付成功")
    private Integer status;

    @ApiModelProperty("支付成功时间")
    private LocalDateTime paySuccessTime;
}
