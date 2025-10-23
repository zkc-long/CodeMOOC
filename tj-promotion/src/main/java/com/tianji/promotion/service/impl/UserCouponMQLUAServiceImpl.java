package com.tianji.promotion.service.impl;

import cn.hutool.core.bean.copier.CopyOptions;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.*;
import com.tianji.promotion.constants.PromotionConstants;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.query.UserCouponQuery;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.enums.ExchangeCodeStatus;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import com.tianji.promotion.strategy.discount.DiscountStrategy;
import com.tianji.promotion.utils.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.tianji.promotion.constants.PromotionConstants.COUPON_CODE_MAP_KEY;
import static com.tianji.promotion.constants.PromotionConstants.COUPON_RANGE_KEY;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-13
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserCouponMQLUAServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {

    private final CouponMapper couponMapper;  //防止循环依赖
    private final IExchangeCodeService exchangeCodeService;
    private final StringRedisTemplate redisTemplate;
    private final RabbitMqHelper mqHelper;

    private static final RedisScript<Long> RECEIVE_COUPON_SCRIPT;
    private static final RedisScript<String> EXCHANGE_COUPON_SCRIPT;

    static {  //通过静态代码块加载脚本
        RECEIVE_COUPON_SCRIPT = RedisScript.of(new ClassPathResource("lua/receive_coupon.lua"), Long.class);
        EXCHANGE_COUPON_SCRIPT = RedisScript.of(new ClassPathResource("lua/exchange_coupon.lua"), String.class);
    }

    /**
     * 领取优惠券
     * @param id 优惠券id
     * 使用LUA脚本后无需加锁也是线程安全的
     */
    //@Transactional
    //@MyLock(name = "lock:coupon:uid:{id}")  //自定义分布式锁改为对优惠券id加锁
    public void receiveCoupon(Long id) {
        //1.执行LUA脚本，判断结果
        //1.1.准备参数
        String key1 = PromotionConstants.COUPON_CACHE_KEY_PREFIX + id;
        String key2 = PromotionConstants.USER_COUPON_CACHE_KEY_PREFIX + id;
        Long userId = UserContext.getUser();
        //1.2.执行脚本
        Long r = redisTemplate.execute(RECEIVE_COUPON_SCRIPT, List.of(key1, key2), userId.toString());
        int result = NumberUtils.null2Zero(r).intValue();
        if (result != 0) {
            // 结果大于0，说明出现异常
            throw new BizIllegalException(PromotionConstants.RECEIVE_COUPON_ERROR_MSG[result - 1]);
        }

        //2.发送消息到mq
        //消息内容：userId、couponId(封装到UserCouponDTO中)
        UserCouponDTO msg = new UserCouponDTO();
        msg.setUserId(userId);
        msg.setCouponId(id);
        mqHelper.send(
                MqConstants.Exchange.PROMOTION_EXCHANGE,
                MqConstants.Key.COUPON_RECEIVE,
                msg);
    }

    /**
     * 从Redis缓存中查询优惠券信息
     * 缓存的信息：优惠券id、领取开始时间、领取结束时间、发放总数量、每个人限领的数量
     * @param id 优惠券id
     * @return 优惠券信息
     */
    private Coupon queryCouponByCache(Long id) {
        //1.拼接key
        String key = PromotionConstants.COUPON_CACHE_KEY_PREFIX + id;

        //2.从Redis缓存中获取数据
        //entries(key)就是Redis中的GETALL指令，返回一个map，键是该key下所有的field，value是该field对应的value
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        Coupon coupon = BeanUtils.mapToBean(entries, Coupon.class, false, CopyOptions.create());
        return coupon;
    }

    /**
     * 兑换码兑换优惠券
     * @param code 兑换码
     * 使用LUA脚本后无需加锁也是线程安全的
     */
    //@Transactional
    //@MyLock(name = "lock:coupon:#{T(com.tianji.common.utils.UserContext).getUser()}")
    public void exchangeCoupon(String code) {
        //1.校验兑换码是否为空
        if (StringUtils.isBlank(code)) {
            throw new BadRequestException("非法参数");
        }

        //2.解析兑换码得到自增id
        long serialNum = CodeUtil.parseCode(code);  //自增id
        log.debug("解析的兑换码自增id：{}", serialNum);

        //3.执行LUA脚本
        Long userId = UserContext.getUser();
        String result = redisTemplate.execute(
                EXCHANGE_COUPON_SCRIPT,
                List.of(COUPON_CODE_MAP_KEY, COUPON_RANGE_KEY),
                String.valueOf(serialNum), String.valueOf(serialNum + 5000), userId.toString());
        long r = NumberUtils.parseLong(result);
        if (r < 10) {
            //异常结果应该是在1~5之间
            throw new BizIllegalException(PromotionConstants.EXCHANGE_COUPON_ERROR_MSG[(int) (r - 1)]);
        }

        //4.发送消息到mq
        //消息内容：userId、couponId、serialNum(封装到UserCouponDTO中)
        UserCouponDTO msg = new UserCouponDTO();
        msg.setUserId(userId);
        msg.setCouponId(r);
        msg.setSerialNum((int) serialNum);
        mqHelper.send(
                MqConstants.Exchange.PROMOTION_EXCHANGE,
                MqConstants.Key.COUPON_EXCHANGE,
                msg);
    }

    /**
     * 校验并生成一个用户券
     * 封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(如果需要)
     * @param userId 用户id
     * @param coupon 优惠券信息
     */
    @Transactional  //事务默认的执行顺序就是比较靠后的，所以这里不改也是先锁再事务，最保险就是在切面类实现Ordered
    //自定义锁注解，代码侵入性低。锁和事务都是注解，要保证先获取锁，再开启事务
    //可以在注解上指定要使用的锁和获取锁失败的策略
    @MyLock(name = "lock:coupon:uid:{userId}",
            lockType = MyLockType.RE_ENTRANT_LOCK,
            lockStrategy = MyLockStrategy.FAIL_AFTER_RETRY_TIMEOUT)
    public void checkAndCreateUserCoupon(Long userId, Coupon coupon, Long serialNum) {
        //这里解决的是同一个用户多线程并发领取同一个优惠券，会出现该优惠券超出限领数的超卖问题
        //对于同一个用户，无法通过乐观锁进行解决，只能通过synchronized悲观锁进行解决
        //synchronized可以直接加在方法上，但是这样锁的粒度太大，锁了所有的用户，我们应该锁的是每一个用户
        //Long类型：-128 ~ 127是同一个对象，超过该区间则是不同的对象，所以不要直接锁Long类型的对象
        //Long.toString底层是new String，所以还是不同的对象，intern方法是强制从常量池中取字符串
        //synchronized (userId.toString().intern()) {
            //1.校验优惠券限领数量
            //获取当前用户对于该优惠券的已领数量
            //表：user_coupon，条件：user_id、coupon_id、统计数量
            Integer count = this.lambdaQuery()
                    .eq(UserCoupon::getUserId, userId)
                    .eq(UserCoupon::getCouponId, coupon.getId())
                    .count();
            if (count != null && count >= coupon.getUserLimit()) {
                throw new BadRequestException("该优惠券已超出每人限领数");
            }

            //2.更新优惠券的已发放数量 + 1
            int result = couponMapper.incrIssueNum(coupon.getId());  //采用这种方式，考虑并发控制，后续仍需修改(乐观锁)
            if (result == 0) {
                throw new BizIllegalException("该优惠券已发放完");
            }

            //3.新增一个用户券
            saveUserCoupon(coupon, userId);

            //4.更新兑换码状态和兑换人(如果需要)
            //如果传的兑换券自增id不为null，则需要更新兑换码状态和兑换人
            if (serialNum != null) {
                exchangeCodeService.lambdaUpdate()
                        .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                        .set(ExchangeCode::getUserId, userId)
                        .eq(ExchangeCode::getId, serialNum)
                        .update();
            }
        //}
        //throw new RuntimeException("故意报错测试事务失效问题");
    }

    /**
     * 分页查询我的优惠券
     * @param query 用户优惠券查询参数
     * @return 我的优惠券分页数据
     */
    public PageDTO<CouponVO> queryMyCouponPage(UserCouponQuery query) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.分页查询我的优惠券
        //表：user_coupon，条件：user_id、status(根据传的优惠券状态过滤)、分页查询
        Page<UserCoupon> page = this.lambdaQuery()
                .eq(UserCoupon::getUserId, userId)
                .eq(UserCoupon::getStatus, query.getStatus())
                //默认排序：优惠券有效期结束时间升序
                .page(query.toMpPage(new OrderItem("term_end_time", true)));
        List<UserCoupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        //3.获取优惠券的详细信息
        //3.1.获取用户券关联的目标优惠券id
        Set<Long> couponIds = records.stream().map(UserCoupon::getCouponId).collect(Collectors.toSet());

        //3.2.根据优惠券id查询优惠券详细信息
        //表：coupon，条件：id(优惠券id，主键)
        List<Coupon> coupons = couponMapper.selectBatchIds(couponIds);

        //4.封装vo返回
        return PageDTO.of(page, BeanUtils.copyList(coupons, CouponVO.class));
    }

    /**
     * 监听到mq消息后异步生成一个用户券
     * 改进前：就是原来的checkAndCreateUserCoupon(将校验优惠券的限领数量和生成用户券的逻辑放在一起)
     * 改进后：利用Redis缓存完成校验优惠券的限领数量(在领取优惠券方法中)，利用mq异步实现生成一个用户券(分离这两个逻辑)
     * 封装更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(如果需要)
     * @param msg 监听到的mq消息(来自领取优惠券/兑换码兑换优惠券)
     * 如果msg中serialNum不为null，则说明msg来自兑换码兑换优惠券，那么需要更新兑换码状态和兑换人
     * 注解：自定义锁注解解决的是优惠券超出限领数的超卖问题，由于改进后把校验优惠券限领数量和生成一个用户券进行了分离
     *      所以自定义锁注解要加到领取优惠券的方法上，本方法只需要加@Transactional注解即可
     */
    @Transactional
    public void createUserCouponAfterMQMessage(UserCouponDTO msg) {
        //1.从db中查询优惠券信息
        Coupon coupon = couponMapper.selectById(msg.getCouponId());
        if (coupon == null) {
            return;  //这里是消费mq消息，如果报错就会重试，所以直接返回即可
        }

        //2.更新优惠券的已发放数量 + 1
        int result = couponMapper.incrIssueNum(coupon.getId());
        if (result == 0) {
            //throw new BizIllegalException("该优惠券已发放完");
            return;
        }

        //3.新增一个用户券
        saveUserCoupon(coupon, msg.getUserId());

        //4.更新兑换码状态和兑换人(如果需要)
        //如果传的msg中兑换券自增id不为null，则需要更新兑换码状态和兑换人
        if (msg.getSerialNum() != null) {
            exchangeCodeService.lambdaUpdate()
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .set(ExchangeCode::getUserId, msg.getUserId())
                    .eq(ExchangeCode::getId, msg.getSerialNum())
                    .update();
        }
    }

    /**
     * 核销指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    @Transactional
    public void writeOffCoupon(List<Long> userCouponIds) {
        // 1.查询优惠券
        List<UserCoupon> userCoupons = listByIds(userCouponIds);
        if (CollUtils.isEmpty(userCoupons)) {
            return;
        }
        // 2.处理数据
        List<UserCoupon> list = userCoupons.stream()
                // 过滤无效券
                .filter(coupon -> {
                    if (coupon == null) {
                        return false;
                    }
                    if (UserCouponStatus.UNUSED != coupon.getStatus()) {
                        return false;
                    }
                    LocalDateTime now = LocalDateTime.now();
                    return !now.isBefore(coupon.getTermBeginTime()) && !now.isAfter(coupon.getTermEndTime());
                })
                // 组织新增数据
                .map(coupon -> {
                    UserCoupon c = new UserCoupon();
                    c.setId(coupon.getId());
                    c.setStatus(UserCouponStatus.USED);
                    return c;
                })
                .collect(Collectors.toList());

        // 4.核销，修改优惠券状态
        boolean success = updateBatchById(list);
        if (!success) {
            return;
        }
        // 5.更新已使用数量
        List<Long> couponIds = userCoupons.stream().map(UserCoupon::getCouponId).collect(Collectors.toList());
        int c = couponMapper.incrUsedNum(couponIds, 1);
        if (c < 1) {
            throw new DbException("更新优惠券使用数量失败！");
        }
    }

    /**
     * 退还指定优惠券
     * @param userCouponIds 用户优惠券id集合
     */
    @Transactional
    public void refundCoupon(List<Long> userCouponIds) {
        // 1.查询优惠券
        List<UserCoupon> userCoupons = listByIds(userCouponIds);
        if (CollUtils.isEmpty(userCoupons)) {
            return;
        }
        // 2.处理优惠券数据
        List<UserCoupon> list = userCoupons.stream()
                // 过滤无效券
                .filter(coupon -> coupon != null && UserCouponStatus.USED == coupon.getStatus())
                // 更新状态字段
                .map(coupon -> {
                    UserCoupon c = new UserCoupon();
                    c.setId(coupon.getId());
                    // 3.判断有效期，是否已经过期，如果过期，则状态为 已过期，否则状态为 未使用
                    LocalDateTime now = LocalDateTime.now();
                    UserCouponStatus status = now.isAfter(coupon.getTermEndTime()) ?
                            UserCouponStatus.EXPIRED : UserCouponStatus.UNUSED;
                    c.setStatus(status);
                    return c;
                }).collect(Collectors.toList());

        // 4.修改优惠券状态
        boolean success = updateBatchById(list);
        if (!success) {
            return;
        }
        // 5.更新已使用数量
        List<Long> couponIds = userCoupons.stream().map(UserCoupon::getCouponId).collect(Collectors.toList());
        int c = couponMapper.incrUsedNum(couponIds, -1);
        if (c < 1) {
            throw new DbException("更新优惠券使用数量失败！");
        }
    }

    /**
     * 分页查询我的优惠券
     * 使用场景：在用户中心查询订单详情的时候，展示订单使用的优惠券信息和优惠券规则
     * @param userCouponIds 用户优惠券id集合
     * @return 订单使用的优惠券信息和优惠券规则
     */
    public List<String> queryDiscountRules(List<Long> userCouponIds) {
        // 1.查询优惠券信息
        List<Coupon> coupons = baseMapper.queryCouponByUserCouponIds(userCouponIds, UserCouponStatus.USED);
        if (CollUtils.isEmpty(coupons)) {
            return CollUtils.emptyList();
        }
        // 2.转换规则
        return coupons.stream()
                .map(c -> DiscountStrategy.getDiscount(c.getDiscountType()).getRule(c))
                .collect(Collectors.toList());
    }

    /**
     * 新增一个用户券
     * @param coupon 优惠券
     * @param userId 用户id
     */
    private void saveUserCoupon(Coupon coupon, Long userId) {
        //1.设置用户券的基本信息
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setUserId(userId);
        userCoupon.setCouponId(coupon.getId());

        //2.设置用户券的有效期信息
        LocalDateTime termBeginTime = coupon.getTermBeginTime();  //优惠券有效期开始时间
        LocalDateTime termEndTime = coupon.getTermEndTime();  //优惠券有效期结束时间
        //如果创建优惠券时选择的是优惠券有效期天数，就不会传优惠券有效期开始时间和结束时间
        if (termBeginTime == null && termEndTime == null) {
            termBeginTime = LocalDateTime.now();
            termEndTime = termBeginTime.plusDays(coupon.getTermDays());
        }
        userCoupon.setTermBeginTime(termBeginTime);
        userCoupon.setTermEndTime(termEndTime);

        //3.新增一个用户券
        this.save(userCoupon);
    }
}
