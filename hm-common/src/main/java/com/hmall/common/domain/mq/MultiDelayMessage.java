package com.hmall.common.domain.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MultiDelayMessage<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private T data;

    private List<Long> delayMillis;

    public static <T> MultiDelayMessage<T> of(T data, Long... delayMillis) {
        return new MultiDelayMessage<>(data, new ArrayList<>(Arrays.asList(delayMillis)));
    }

    public Long removeNextDelay() {
        return delayMillis.remove(0);
    }

    public boolean hasNextDelay() {
        return delayMillis != null && !delayMillis.isEmpty();
    }
}
