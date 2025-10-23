package com.tianji.promotion.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.promotion.domain.query.CodeQuery;
import com.tianji.promotion.domain.vo.ExchangeCodeVO;

/**
 * <p>
 * 兑换码 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
public interface IExchangeCodeService extends IService<ExchangeCode> {

    /**
     * 异步生成兑换码
     * @param coupon 优惠券信息
     */
    void asyncGenerateExchangeCode(Coupon coupon);

    /**
     * 分页查询兑换码
     * @param query 兑换码查询参数
     * @return 兑换码实体分页数据
     */
    PageDTO<ExchangeCodeVO> queryExchangeCodeByPage(CodeQuery query);

    /**
     * 设置兑换码的状态(Redis的bitmap结构)
     * @param serialNum 自增id
     * @param flag 现在要设置的兑换码状态(true表示现在设置兑换码为已兑换，false表示现在重置兑换码为未兑换)
     * @return 设置结果(之前的兑换码状态，true表示之前的兑换码状态为已兑换，false表示之前的兑换吗状态未为兑换)
     */
    boolean updateExchangeCodeMark(long serialNum, boolean flag);

    /**
     * 根据兑换码序列号查询兑换码对应的优惠券id
     * @param serialNum 兑换码序列号(自增id)
     * @return 兑换码对应的优惠券id
     */
    Long exchangeTargetId(long serialNum);
}
