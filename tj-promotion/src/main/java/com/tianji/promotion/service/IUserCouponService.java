package com.tianji.promotion.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.UserCoupon;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.promotion.domain.query.UserCouponQuery;
import com.tianji.promotion.domain.vo.CouponVO;

import java.util.List;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-13
 */
public interface IUserCouponService extends IService<UserCoupon> {

    /**
     * 领取优惠券
     * @param id 优惠券id
     */
    void receiveCoupon(Long id);

    /**
     * 兑换码兑换优惠券
     * @param code 兑换码
     */
    void exchangeCoupon(String code);

    /**
     * 校验并生成一个用户券
     * 封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(如果需要)
     * @param userId 用户id
     * @param coupon 优惠券信息
     */
    void checkAndCreateUserCoupon(Long userId, Coupon coupon, Long serialNum);

    /**
     * 分页查询我的优惠券
     * @param query 用户优惠券查询参数
     * @return 我的优惠券分页数据
     */
    PageDTO<CouponVO> queryMyCouponPage(UserCouponQuery query);

    /**
     * 监听到mq消息后异步生成一个用户券
     * 改进前:就是原来的checkAndCreateUserCoupon(将校验优惠券的限领数量和生成用户券的逻辑放在一起)
     * 改进后:利用Redis缓存完成校验优惠券的限领数量，利用mq异步实现生成一个用户券(分离这两个逻辑)
     * 封装更新优惠券的已领取数量 + 1、新增一个用户券
     * @param msg 监听到的领取优惠券发送的消息
     */
    void createUserCouponAfterMQMessage(UserCouponDTO msg);

    /**
     * 核销指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    void writeOffCoupon(List<Long> userCouponIds);

    /**
     * 退还指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    void refundCoupon(List<Long> userCouponIds);

    /**
     * 分页查询我的优惠券
     * 使用场景：在用户中心查询订单详情的时候，展示订单使用的优惠券信息和优惠券规则
     * @param userCouponIds 用户优惠券id集合
     * @return 订单使用的优惠券信息和优惠券规则
     */
    List<String> queryDiscountRules(List<Long> userCouponIds);
}
