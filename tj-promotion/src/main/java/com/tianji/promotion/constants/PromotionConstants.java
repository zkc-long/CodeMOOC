package com.tianji.promotion.constants;

public interface PromotionConstants {

    String COUPON_CODE_SERIAL_KEY = "coupon:code:serial";  //自增长id对应的键
    String COUPON_CODE_MAP_KEY = "coupon:code:map";  //校验兑换码是否兑换的键，借助于redis的bitmap结构

    String COUPON_CACHE_KEY_PREFIX = "prs:coupon:";  //优惠券信息缓存的键前缀，后面拼接优惠券id
    String USER_COUPON_CACHE_KEY_PREFIX = "prs:user:coupon:";  //用户优惠券已领取数量缓存的键前缀，后面拼接优惠券id
    String COUPON_RANGE_KEY = "coupon:code:range";  //优惠券id对应兑换码序列号最大值缓存的键

    String[] RECEIVE_COUPON_ERROR_MSG = {
            "活动未开始",
            "库存不足",
            "活动已经结束",
            "领取次数过多",
    };
    String[] EXCHANGE_COUPON_ERROR_MSG = {
            "兑换码已兑换",
            "无效兑换码",
            "活动未开始",
            "活动已经结束",
            "领取次数过多",
    };
}