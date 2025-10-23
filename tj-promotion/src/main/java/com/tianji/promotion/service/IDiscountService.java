package com.tianji.promotion.service;

import com.tianji.api.dto.promotion.CouponDiscountDTO;
import com.tianji.api.dto.promotion.OrderCouponDTO;
import com.tianji.api.dto.promotion.OrderCourseDTO;

import java.util.List;

public interface IDiscountService {

    /**
     * 查询可用优惠券方案
     * @param orderCourses 订单中的课程信息
     * @return 订单的可用优惠券及折扣信息(可用优惠券方案集合)
     * 该方法是给tj-trade服务远程调用使用的
     */
    List<CouponDiscountDTO> findDiscountSolution(List<OrderCourseDTO> orderCourses);

    /**
     * 根据券方案计算订单优惠明细
     * @param orderCouponDTO 订单中课程及优惠券信息
     * @return 订单优惠明细
     */
    CouponDiscountDTO queryDiscountDetailByOrder(OrderCouponDTO orderCouponDTO);
}