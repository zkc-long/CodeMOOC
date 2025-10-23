package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.promotion.constants.PromotionConstants;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.query.CodeQuery;
import com.tianji.promotion.domain.vo.ExchangeCodeVO;
import com.tianji.promotion.mapper.ExchangeCodeMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.utils.CodeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.tianji.promotion.constants.PromotionConstants.COUPON_RANGE_KEY;

/**
 * <p>
 * 兑换码 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExchangeCodeServiceImpl extends ServiceImpl<ExchangeCodeMapper, ExchangeCode> implements IExchangeCodeService {

    private final StringRedisTemplate redisTemplate;

    /**
     * 异步生成兑换码
     * @param coupon 优惠券信息
     */
    @Async("generateExchangeCodeExecutor")  //使用generateExchangeCodeExecutor自定义线程池中的线程异步执行
    public void asyncGenerateExchangeCode(Coupon coupon) {
        log.debug("生成兑换码的线程名：{}", Thread.currentThread().getName());
        Integer totalNum = coupon.getTotalNum();  //代表优惠券的发放总数量，也就是需要生成的兑换码总数量
        //方式1：循环次数为totalNum，循环中单个获取自增id，每次都执行incr指令(效率不高)
        //方式2：只执行一次incrby指令，得到自增id的最大值，然后在循环中生成兑换码(只需要操作一次redis)
        //1.生成自增id，借助redis的incr指令
        Long increment = redisTemplate.opsForValue()
                .increment(PromotionConstants.COUPON_CODE_SERIAL_KEY, totalNum);
        if (increment == null) {
            return;
        }
        int maxSerialNum = increment.intValue();  //本次自增id的最大值
        int begin = maxSerialNum - totalNum + 1;  //本次自增id的循环开始值

        //2.循环生成兑换码，调用工具类生成兑换码
        List<ExchangeCode> list = new ArrayList<>();
        for (int serialNum = begin; serialNum <= maxSerialNum; serialNum++) {
            //参数1是自增id，参数2是优惠券id(内部会计算新鲜值 -> 0 ~ 15之间的数字，然后找对应的秘钥)
            String code = CodeUtil.generateCode(serialNum, coupon.getId());

            //3.封装兑换码的po类
            ExchangeCode exchangeCode = new ExchangeCode();
            exchangeCode.setId(serialNum);  //兑换码id，ExchangeCode这个po类的主键生成策略需要修改为INPUT
            exchangeCode.setCode(code);  //兑换码
            exchangeCode.setExchangeTargetId(coupon.getId());  //目标优惠券id
            exchangeCode.setExpiredTime(coupon.getIssueEndTime());  //兑换码过期时间，就是优惠券的领取结束时间
            list.add(exchangeCode);
        }

        //4.批量保存兑换码
        //表：exchange_code
        this.saveBatch(list);

        //5.将优惠券id和兑换码序列号的最大值写入Redis缓存中
        //member：couponId，score：兑换码序列号的最大值
        redisTemplate.opsForZSet().add(COUPON_RANGE_KEY, coupon.getId().toString(), maxSerialNum);
    }

    /**
     * 分页查询兑换码
     * @param query 兑换码查询参数
     * @return 兑换码实体分页数据
     */
    public PageDTO<ExchangeCodeVO> queryExchangeCodeByPage(CodeQuery query) {
        //1.分页查询兑换码
        //表：exchange_code，条件：兑换码对应的优惠券id，兑换码状态，分页参数
        Page<ExchangeCode> page = this.lambdaQuery()
                .eq(ExchangeCode::getExchangeTargetId, query.getCouponId())
                .eq(ExchangeCode::getStatus, query.getStatus())
                .page(query.toMpPage());

        //2.封装vo返回
        return PageDTO.of(page, c -> new ExchangeCodeVO(c.getId(), c.getCode()));
    }

    /**
     * 设置兑换码的状态(Redis的bitmap结构)
     * @param serialNum 自增id
     * @param flag 现在要设置的兑换码状态(true表示现在设置兑换码为已兑换，false表示现在重置兑换码为未兑换)
     * @return 设置结果(之前的兑换码状态，true表示之前的兑换码状态为已兑换，false表示之前的兑换吗状态未为兑换)
     */
    public boolean updateExchangeCodeMark(long serialNum, boolean flag) {
        //1.声明key
        String key = PromotionConstants.COUPON_CODE_MAP_KEY;

        //2.修改兑换码的自增id对于的offset的值
        Boolean aBoolean = redisTemplate.opsForValue().setBit(key, serialNum, flag);
        return aBoolean != null && aBoolean;
    }

    /**
     * 根据兑换码序列号查询兑换码对应的优惠券id
     * @param serialNum 兑换码序列号(自增id)
     * @return 兑换码对应的优惠券id
     */
    public Long exchangeTargetId(long serialNum) {
        //1.查询score值比当前序列号大的第一个优惠券
        Set<String> results = redisTemplate.opsForZSet().rangeByScore(
                COUPON_RANGE_KEY, serialNum, serialNum + 5000, 0L, 1L);
        if (CollUtils.isEmpty(results)) {
            return null;
        }

        //2.数据转换
        String next = results.iterator().next();
        return Long.parseLong(next);
    }
}
