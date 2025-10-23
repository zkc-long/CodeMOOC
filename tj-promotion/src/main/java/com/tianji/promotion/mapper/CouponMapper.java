package com.tianji.promotion.mapper;

import com.tianji.promotion.domain.po.Coupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 Mapper 接口
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
public interface CouponMapper extends BaseMapper<Coupon> {

    /**
     * 更新优惠券已发放数量(优惠券的已发放数量 + 1)
     * @param id 优惠券id
     * 乐观锁：更新数据时检查该数据是否被更改
     * 版本号法：参数传递issueNum(之前的优惠券已发放数量)，sql语句加上and issue_num = #{issueNum}，确保数据没有被更改
     * 但是并不是每一次都是最后一张优惠券的超卖场景，如果优惠券数量明显足够的情况下不需要严格要求数据一定没有被修改
     * 所以不使用版本号法，而是直接判断issue_num < total_num，只要当前更新时优惠券的已发放数量小于总数量就更新
     * 解决的是多用户同时领取优惠券时出现的超卖问题
     * 返回值：where条件不成立不会报错，而是更新失败，返回0。因此，要对方法的返回值做判断
     */
    @Update("update coupon set issue_num = issue_num + 1 where id = #{id} and issue_num < total_num")
    int incrIssueNum(@Param("id") Long id);

    /**
     * 批量更新优惠券已使用数量(优惠券的已使用数量 + 1)
     * @param couponIds 优惠券id列表
     * @param i 优惠券已使用数量
     * @return 更新数量
     */
    int incrUsedNum(List<Long> couponIds, int i);
}
