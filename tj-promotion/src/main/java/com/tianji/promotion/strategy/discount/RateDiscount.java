package com.tianji.promotion.strategy.discount;

import com.tianji.common.utils.NumberUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.promotion.domain.po.Coupon;
import lombok.RequiredArgsConstructor;

/**
 * 打折券
 */
@RequiredArgsConstructor
public class RateDiscount implements Discount {

    private static final String RULE_TEMPLATE = "满{}打{}折，上限{}元";

    @Override
    public boolean canUse(int totalAmount, Coupon coupon) {
        return totalAmount >= coupon.getThresholdAmount();  //订单总金额 >= 优惠券使用门槛
    }

    @Override
    public int calculateDiscount(int totalAmount,  Coupon coupon) {
        //计算折扣，扩大100倍计算，向下取整，单位是分
        //discountValue是折扣值，如果是满减则存的是满减金额，如果是折扣，则存折扣率，8折就是存80
        //计算出的折扣金额要和最高优惠金额进行比较，取小
        return Math.min(coupon.getMaxDiscountAmount(), totalAmount * (100 - coupon.getDiscountValue()) / 100);
    }

    @Override
    public String getRule( Coupon coupon) {
        return StringUtils.format(
                RULE_TEMPLATE,
                //scaleToStr是将值往前移位，数据库存的钱的单位为分，这里需要转换成元，前移2位
                //打9折存的折扣值是90，这里要要显示打几折，所以要除以10，前移1位
                NumberUtils.scaleToStr(coupon.getThresholdAmount(), 2),
                NumberUtils.scaleToStr(coupon.getDiscountValue(), 1),
                NumberUtils.scaleToStr(coupon.getMaxDiscountAmount(), 2)
        );
    }
}
