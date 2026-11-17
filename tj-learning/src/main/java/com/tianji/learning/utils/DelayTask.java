package com.tianji.learning.utils;

import lombok.Data;

import java.time.Duration;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

/**
 * 延迟队列实现类
 * @param <T>
 */

@Data
public class DelayTask<T> implements Delayed {

    private long delay; // 执行时间

    public DelayTask(Duration delay /* 时间段 */, T data) {
        this.delay = delay.toNanos() + System.nanoTime();
        this.data = data;
    }

    private T data; // 任务数据

    @Override
    public long getDelay(TimeUnit unit) {
        return unit.convert(delay - System.nanoTime(), TimeUnit.NANOSECONDS);
    }

    @Override
    public int compareTo(Delayed o) {
        long l = this.getDelay(TimeUnit.NANOSECONDS) - o.getDelay(TimeUnit.NANOSECONDS);
        if(l > 0){
            return 1;
        }else if(l < 0){
            return -1;
        }
        return 0;
    }
}
