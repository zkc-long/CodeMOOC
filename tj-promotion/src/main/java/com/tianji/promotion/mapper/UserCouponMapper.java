package com.tianji.promotion.mapper;

import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.UserCoupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tianji.promotion.enums.UserCouponStatus;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 Mapper 接口
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-13
 */
public interface UserCouponMapper extends BaseMapper<UserCoupon> {

    /**
     * 查询用户优惠券
     * @param userId 用户id
     * @return 查询当前用户所有可用的优惠券
     * 查哪些字段：优惠券的规则(类型、是否限定作用范围、门槛、折扣值、最大折扣值)、优惠券id、用户券id
     * 查询的结果大部分都是Coupon中的字段，因此用Coupon对象接收
     * 用户券id也需要返回，改为用Coupon的creater字段来接收，因此查询时需要将UserCoupon的id起别名为creater
     */
    @Select("select c.id, c.discount_type, c.`specific`, c.threshold_amount, c.discount_value, c.max_discount_amount, " +
            "uc.id as creater\n" +
            "from\n" +
            "coupon c\n" +
            "inner join user_coupon uc on c.id = uc.coupon_id\n" +
            "where uc.user_id = #{userId} and uc.`status` = 1")
    List<Coupon> queryMyCoupns(Long userId);

    List<Coupon> queryCouponByUserCouponIds(
            @Param("userCouponIds") List<Long> userCouponIds,
            @Param("status")  UserCouponStatus status);
}
