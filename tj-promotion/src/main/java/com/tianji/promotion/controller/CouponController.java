package com.tianji.promotion.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.service.ICouponService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
@Api(tags = "优惠券相关接口")
@RestController
@RequestMapping("/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final ICouponService couponService;

    /**
     * 新增优惠券-管理端
     * @param dto 优惠券表单数据
     */
    @ApiOperation("新增优惠券-管理端")
    @PostMapping
    public void saveCoupon(@RequestBody @Validated CouponFormDTO dto) {
        couponService.saveCoupon(dto);
    }

    /**
     * 分页查询优惠券列表-管理端
     * @param query 优惠券查询参数
     * @return 优惠券分页数据
     */
    @ApiOperation("分页查询优惠券列表-管理端")
    @GetMapping("/page")
    public PageDTO<CouponPageVO> queryCouponByPage(CouponQuery query) {
        return couponService.queryCouponByPage(query);
    }

    /**
     * 发放优惠券
     * @param id 优惠券id
     * @param dto 优惠券发放的表单实体(其实这里面也包含优惠券id)
     */
    @ApiOperation("发放优惠券")
    @PutMapping("/{id}/issue")
    public void issueCoupon(@PathVariable Long id, @RequestBody @Validated CouponIssueFormDTO dto) {
        couponService.issueCoupon(id, dto);
    }

    /**
     * 根据id修改优惠券
     * @param id 优惠券id
     * @param dto 优惠券表单数据
     */
    @ApiOperation("根据id修改优惠券")
    @PutMapping("/{id}")
    public void updateCouponById(@PathVariable Long id, @RequestBody @Validated CouponFormDTO dto) {
        couponService.updateCouponById(id, dto);
    }

    /**
     * 根据id删除优惠券
     * @param id 优惠券id
     */
    @ApiOperation("根据id删除优惠券")
    @DeleteMapping("/{id}")
    public void deleteCouponById(@PathVariable Long id) {
        couponService.deleteCouponById(id);
    }

    /**
     * 根据id查询优惠券详细信息
     * @param id 优惠券id
     * @return 优惠券详细信息
     */
    @ApiOperation("根据id查询优惠券详细信息")
    @GetMapping("/{id}")
    public CouponDetailVO queryCouponById(@PathVariable Long id) {
        return couponService.queryCouponById(id);
    }

    /**
     * 根据id暂停发放优惠券
     * @param id 优惠券id
     */
    @ApiOperation("根据id暂停发放优惠券")
    @PutMapping("/{id}/pause")
    public void pauseIssueCouponById(@PathVariable Long id) {
        couponService.pauseIssueCouponById(id);
    }

    /**
     * 查询发放中的优惠券列表-用户端
     * @return 发放中的优惠券列表
     */
    @ApiOperation("查询发放中的优惠券列表-用户端")
    @GetMapping("/list")
    public List<CouponVO> queryIssuingCoupons() {
        return couponService.queryIssuingCoupons();
    }
}
