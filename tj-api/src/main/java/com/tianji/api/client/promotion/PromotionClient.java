package com.tianji.api.client.promotion;

import com.tianji.api.client.promotion.fallback.PromotionClientFallback;
import com.tianji.api.dto.promotion.CouponDiscountDTO;
import com.tianji.api.dto.promotion.OrderCouponDTO;
import com.tianji.api.dto.promotion.OrderCourseDTO;
import io.swagger.annotations.ApiParam;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 促销服务的feign客户端
 */
@FeignClient(value = "promotion-service", fallbackFactory = PromotionClientFallback.class)
public interface PromotionClient {

    /**
     * 查询可用优惠券方案
     * @param orderCourses 订单中的课程信息
     * @return 订单的可用优惠券及折扣信息(可用优惠券方案集合)
     * 该方法是给tj-trade服务远程调用使用的
     */
    @PostMapping("/user-coupons/available")
    List<CouponDiscountDTO> findDiscountSolution(@RequestBody List<OrderCourseDTO> orderCourses);

    /**
     * 根据券方案计算订单优惠明细
     * @param orderCouponDTO 订单中课程及优惠券信息
     * @return 订单优惠明细
     */
    @PostMapping("/user-coupons/discount")
    CouponDiscountDTO queryDiscountDetailByOrder(@RequestBody OrderCouponDTO orderCouponDTO);

    /**
     * 核销指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    @PutMapping("/user-coupons/use")
    void writeOffCoupon(@ApiParam("用户优惠券id集合") @RequestParam("couponIds") List<Long> userCouponIds);

    /**
     * 退还指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    @PutMapping("/user-coupons/refund")
    void refundCoupon(@ApiParam("用户优惠券id集合") @RequestParam("couponIds") List<Long> userCouponIds);

    /**
     * 分页查询我的优惠券
     * 使用场景：在用户中心查询订单详情的时候，展示订单使用的优惠券信息和优惠券规则
     * @param userCouponIds 用户优惠券id集合
     * @return 订单使用的优惠券信息和优惠券规则
     */
    @GetMapping("/user-coupons/rules")
    List<String> queryDiscountRules(
            @ApiParam("用户优惠券id集合") @RequestParam("couponIds") List<Long> userCouponIds);
}
