package com.tianji.promotion.task;

import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.promotion.constants.PromotionConstants;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.service.ICouponService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class CouponIssueTask {

    private final ICouponService couponService;
    private final StringRedisTemplate redisTemplate;

    /**
     * 定时开始发放优惠券
     */
    @XxlJob("beginCouponIssueJob")
    public void beginCouponIssue() {
        log.debug("正在执行开始发放优惠券的任务");
        //1.查询所有符合条件的优惠券
        //表：coupon，条件：状态为未发放、开始发放时间小于当前时间
        List<Coupon> needIssueCoupons = couponService
                .lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.UN_ISSUE)
                .le(Coupon::getIssueBeginTime, LocalDateTime.now())
                .list();  //直接查询所有，不分页、不分片

        //2.判断需要开始发放的优惠券集合是否为空
        if (CollUtils.isEmpty(needIssueCoupons)) {
            log.debug("没有需要开始发放的优惠券");
            return;
        }

        //3.批量发放符合条件的优惠券
        log.debug("开始批量发放{}张优惠券", needIssueCoupons.size());
        couponService.issueCouponBatch(needIssueCoupons);

        //4.批量将优惠券信息缓存到Redis中
        //选择定时发放 -> 领取开始时间和领取结束时间都传，所以不需要补充字段值
        cacheCouponInfoBatch(needIssueCoupons);
    }

    /**
     * 批量将优惠券信息缓存到Redis中
     * @param needIssueCoupons 需要开始发放的优惠券集合
     * 缓存的信息：优惠券id、领取开始时间、领取结束时间、发放总数量、每个人限领的数量，结构：Hash
     */
    private void cacheCouponInfoBatch(List<Coupon> needIssueCoupons) {
        log.debug("开始批量缓存{}张优惠券信息", needIssueCoupons.size());
        for (Coupon coupon : needIssueCoupons) {
            //1.拼接Redis中缓存优惠券信息的key
            String key = PromotionConstants.COUPON_CACHE_KEY_PREFIX + coupon.getId();  //prs:coupon:优惠券id

            //2.组织数据
            Map<String, String> map = new HashMap<>(4);
            map.put("issueBeginTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueBeginTime())));
            map.put("issueEndTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueEndTime())));
            map.put("totalNum", String.valueOf(coupon.getTotalNum()));
            map.put("userLimit", String.valueOf(coupon.getUserLimit()));

            //3.写缓存
            redisTemplate.opsForHash().putAll(key, map);
        }
    }

    /**
     * 定时结束发放优惠券
     */
    @XxlJob("endCouponIssueJob")
    public void endCouponIssue() {
        log.debug("正在执行结束发放优惠券的任务");
        //1.查询所有符合条件的优惠券
        //表：coupon，条件：状态为进行中、结束发放时间小于当前时间
        List<Coupon> needEndCoupons = couponService
                .lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.ISSUING)
                .le(Coupon::getIssueEndTime, LocalDateTime.now())
                .list();  //直接查询所有，不分页、不分片

        //2.判断需要结束发放的优惠券集合是否为空
        if (CollUtils.isEmpty(needEndCoupons)) {
            log.debug("没有需要结束发放的优惠券");
            return;
        }

        //3.批量结束发放符合条件的优惠券
        log.debug("开始批量结束发放{}张优惠券", needEndCoupons.size());
        couponService.endCouponBatch(needEndCoupons);

        //4.批量删除Redis中优惠券信息缓存
        log.debug("开始批量删除{}张优惠券信息缓存", needEndCoupons.size());
        for (Coupon coupon : needEndCoupons) {
            redisTemplate.delete(PromotionConstants.COUPON_CACHE_KEY_PREFIX + coupon.getId());
        }
    }
}
