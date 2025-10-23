package com.tianji.promotion.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponVO;

import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
public interface ICouponService extends IService<Coupon> {

    /**
     * 新增优惠券-管理端
     * @param dto 优惠券表单数据
     */
    void saveCoupon(CouponFormDTO dto);

    /**
     * 分页查询优惠券列表-管理端
     * @param query 优惠券查询参数
     * @return 优惠券分页数据
     */
    PageDTO<CouponPageVO> queryCouponByPage(CouponQuery query);

    /**
     * 发放优惠券
     * @param id 优惠券id
     * @param dto 优惠券发放的表单实体(其实这里面也包含优惠券id)
     */
    void issueCoupon(Long id, CouponIssueFormDTO dto);

    /**
     * 根据id修改优惠券
     * @param id 优惠券id
     * @param dto 优惠券表单数据
     */
    void updateCouponById(Long id, CouponFormDTO dto);

    /**
     * 根据id删除优惠券
     * @param id 优惠券id
     */
    void deleteCouponById(Long id);

    /**
     * 根据id查询优惠券详细信息
     * @param id 优惠券id
     * @return 优惠券详细信息
     */
    CouponDetailVO queryCouponById(Long id);

    /**
     * 批量发放优惠券
     * @param needIssueCoupons 需要开始发放的优惠券列表
     */
    void issueCouponBatch(List<Coupon> needIssueCoupons);

    /**
     * 批量结束发放优惠券
     * @param needEndCoupons 需要结束发放的优惠券列表
     */
    void endCouponBatch(List<Coupon> needEndCoupons);

    /**
     * 根据id暂停发放优惠券
     * @param id 优惠券id
     */
    void pauseIssueCouponById(Long id);

    /**
     * 查询发放中的优惠券列表-用户端
     * @return 发放中的优惠券列表
     */
    List<CouponVO> queryIssuingCoupons();
}
