package com.tianji.promotion.utils;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 自定义锁注解
 */
//元注解
@Retention(RetentionPolicy.RUNTIME)  //运行时生效
@Target(ElementType.METHOD)  //加在方法上
public @interface MyLock {
    String name();

    long waitTime() default 1;

    long leaseTime() default -1;

    TimeUnit unit() default TimeUnit.SECONDS;

    //代表当前使用锁的类型，默认是可重入锁
    MyLockType lockType() default MyLockType.RE_ENTRANT_LOCK;

    //代表获取锁失败的策略，默认是重试超时后失败：有限重试 + 抛出异常的组合
    MyLockStrategy lockStrategy() default MyLockStrategy.FAIL_AFTER_RETRY_TIMEOUT;
}