//package com.tianji.promotion.service.impl;
//
//import com.baomidou.mybatisplus.core.metadata.OrderItem;
//import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
//import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
//import com.tianji.common.domain.dto.PageDTO;
//import com.tianji.common.exceptions.BadRequestException;
//import com.tianji.common.exceptions.BizIllegalException;
//import com.tianji.common.utils.BeanUtils;
//import com.tianji.common.utils.CollUtils;
//import com.tianji.common.utils.StringUtils;
//import com.tianji.common.utils.UserContext;
//import com.tianji.promotion.domain.po.Coupon;
//import com.tianji.promotion.domain.po.ExchangeCode;
//import com.tianji.promotion.domain.po.UserCoupon;
//import com.tianji.promotion.domain.query.UserCouponQuery;
//import com.tianji.promotion.domain.vo.CouponVO;
//import com.tianji.promotion.enums.CouponStatus;
//import com.tianji.promotion.enums.ExchangeCodeStatus;
//import com.tianji.promotion.mapper.CouponMapper;
//import com.tianji.promotion.mapper.UserCouponMapper;
//import com.tianji.promotion.service.IExchangeCodeService;
//import com.tianji.promotion.service.IUserCouponService;
//import com.tianji.promotion.utils.CodeUtil;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.redisson.api.RLock;
//import org.redisson.api.RedissonClient;
//import org.springframework.aop.framework.AopContext;
//import org.springframework.data.redis.core.StringRedisTemplate;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Transactional;
//
//import java.time.LocalDateTime;
//import java.util.List;
//import java.util.Set;
//import java.util.stream.Collectors;
//
///**
// * <p>
// * 用户领取优惠券的记录，是真正使用的优惠券信息 服务实现类
// * </p>
// *
// * @author JasonYu
// * @since 2025-10-13
// */
//@Slf4j
//@Service
//@RequiredArgsConstructor
//public class UserCouponRedissonServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {
//
//    private final CouponMapper couponMapper;  //防止循环依赖
//    private final IExchangeCodeService exchangeCodeService;
//    private final StringRedisTemplate redisTemplate;
//    private final RedissonClient redissonClient;
//
//    /**
//     * 领取优惠券
//     * @param id 优惠券id
//     */
//    //@Transactional
//    public void receiveCoupon(Long id) {
//        //1.根据id查询优惠券信息，并做相关校验
//        //1.1.校验优惠券id是否为空
//        if (id == null) {
//            throw new BadRequestException("非法参数");
//        }
//        //1.2.根据id查询优惠券
//        Coupon coupon = couponMapper.selectById(id);
//        //1.3.校验优惠券是否存在
//        if (coupon == null) {
//            throw new BadRequestException("优惠券不存在");
//        }
//        //1.4.校验优惠券状态
//        if (coupon.getStatus() != CouponStatus.ISSUING) {
//            throw new BadRequestException("该优惠券状态不是正在发放中");
//        }
//        //1.5.校验优惠券发放时间
//        LocalDateTime now = LocalDateTime.now();
//        if (now.isBefore(coupon.getIssueBeginTime()) || now.isAfter(coupon.getIssueEndTime())) {
//            throw new BadRequestException("该优惠券已过期或未开始发放");
//        }
//        //1.6.校验优惠券库存
//        if (coupon.getTotalNum() <= 0 || coupon.getIssueNum() >= coupon.getTotalNum()) {
//            throw new BadRequestException("该优惠券库存不足");
//        }
//        /*//1.7.校验优惠券限领数量
//        Long userId = UserContext.getUser();
//        //获取当前用户对于该优惠券的已领数量
//        //表：user_coupon，条件：user_id、coupon_id、统计数量
//        Integer count = this.lambdaQuery()
//                .eq(UserCoupon::getUserId, userId)
//                .eq(UserCoupon::getCouponId, id)
//                .count();
//        if (count != null && count >= coupon.getUserLimit()) {
//            throw new BadRequestException("该优惠券已超出每人限领数");
//        }
//
//        //2.更新优惠券的已发放数量 + 1
//        //不能这样写，因为会出现并发问题。校验库存是从db中查，上面的校验库存和这个更新db不是原子性的
//        //也就是如果同时有两个用户领取该优惠券，但是该优惠券其实只有一张，同时校验都没问题，就会更新两次db，出现超卖问题
//        //coupon.setIssueNum(coupon.getIssueNum() + 1);
//        //couponMapper.updateById(coupon);
//        couponMapper.incrIssueNum(id);  //采用这种方式，考虑并发控制，后续仍需修改(乐观锁)
//
//        //3.新增一个用户券
//        saveUserCoupon(coupon, userId);*/
//        Long userId = UserContext.getUser();
//        //1.7.校验并生成一个用户券(通过Redisson实现分布式锁)
//        //封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(此处不需要)
//        String key = "lock:coupon:uid" + userId;
//        RLock lock = redissonClient.getLock(key);  //获取锁对象
//        try {
//            boolean isLock = lock.tryLock();  //看门狗机制不能设置失效时间，采用默认的失效时间30秒
//            if (!isLock) {
//                throw new BizIllegalException("操作太频繁了");
//            }
//
//            //从AOP上下文中，获取当前类的代理对象
//            IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
//            //checkAndCreateUserCoupon(userId, coupon, null);  这种写法是调用原对象的方法
//            //这种写法调用代理对象的方法，方法是有事务处理的
//            userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon, null);
//        }finally {
//            lock.unlock();
//        }
//    }
//
//    /**
//     * 兑换码兑换优惠券
//     * @param code 兑换码
//     */
//    //@Transactional
//    public void exchangeCoupon(String code) {
//        //1.校验兑换码是否为空
//        if (StringUtils.isBlank(code)) {
//            throw new BadRequestException("非法参数");
//        }
//
//        //2.解析兑换码得到自增id
//        long serialNum = CodeUtil.parseCode(code);  //自增id
//        log.debug("解析的兑换码自增id：{}", serialNum);
//
//        //3.判断兑换码是否已兑换
//        //采用Redis的bitmap结果，执行setbit key offset 1，如果方法返回为true代表兑换码已兑换(设置兑换码的状态)
//        //细节1：@Transactional是针对MySQL的事务，对于Redis无效，如果第3步已经setbit成功但是后续报错，就会出现数据不一致
//        //解决办法，把第4步~第9步的操作全部放到try中，如果报错就执行catch中代码，将兑换码的状态重置
//        boolean result = exchangeCodeService.updateExchangeCodeMark(serialNum, true);
//        if (result) {
//            //说明兑换码已经被兑换了
//            throw new BizIllegalException("该兑换码已经被兑换");
//        }
//
//        try {
//            //4.根据自增id主键查询兑换码，判断兑换码是否存在
//            ExchangeCode exchangeCode = exchangeCodeService.getById(serialNum);
//            if (exchangeCode == null) {
//                throw new BizIllegalException("该兑换码不存在");
//            }
//
//            //5.判断兑换码是否过期
//            LocalDateTime now = LocalDateTime.now();
//            LocalDateTime expiredTime = exchangeCode.getExpiredTime();
//            if (now.isAfter(expiredTime)) {
//                throw new BizIllegalException("该兑换码已过期");
//            }
//
//            //6.查询用户id和优惠券信息
//            Long userId = UserContext.getUser();
//            Coupon coupon = couponMapper.selectById(exchangeCode.getExchangeTargetId());
//            if (coupon == null) {
//                throw new BizIllegalException("该兑换码对应的优惠券不存在");
//            }
//
//            //7.校验并生成一个用户券
//            //封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(此处需要)
//            synchronized (userId.toString().intern()) {
//                //从AOP上下文中，获取当前类的代理对象
//                IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
//                //checkAndCreateUserCoupon(userId, coupon, null);  这种写法是调用原对象的方法
//                //这种写法调用代理对象的方法，方法是有事务处理的
//                userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon, serialNum);
//            }
//
//        }catch (Exception e) {
//            //8.将兑换码的状态重置
//            exchangeCodeService.updateExchangeCodeMark(serialNum, false);
//            //细节2：在catch中仍然要抛出异常，否则捕获异常走catch不抛出的话，会让用户认为方法是正常结束的，无法发现错误
//            throw e;
//        }
//    }
//
//    /**
//     * 校验并生成一个用户券
//     * 封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(如果需要)
//     * @param userId 用户id
//     * @param coupon 优惠券信息
//     */
//    @Transactional
//    public void checkAndCreateUserCoupon(Long userId, Coupon coupon, Long serialNum) {
//        //这里解决的是同一个用户多线程并发领取同一个优惠券，会出现该优惠券超出限领数的超卖问题
//        //对于同一个用户，无法通过乐观锁进行解决，只能通过synchronized悲观锁进行解决
//        //synchronized可以直接加在方法上，但是这样锁的粒度太大，锁了所有的用户，我们应该锁的是每一个用户
//        //Long类型：-128 ~ 127是同一个对象，超过该区间则是不同的对象，所以不要直接锁Long类型的对象
//        //Long.toString底层是new String，所以还是不同的对象，intern方法是强制从常量池中取字符串
//        //synchronized (userId.toString().intern()) {
//            //1.校验优惠券限领数量
//            //获取当前用户对于该优惠券的已领数量
//            //表：user_coupon，条件：user_id、coupon_id、统计数量
//            Integer count = this.lambdaQuery()
//                    .eq(UserCoupon::getUserId, userId)
//                    .eq(UserCoupon::getCouponId, coupon.getId())
//                    .count();
//            if (count != null && count >= coupon.getUserLimit()) {
//                throw new BadRequestException("该优惠券已超出每人限领数");
//            }
//
//            //2.更新优惠券的已发放数量 + 1
//            couponMapper.incrIssueNum(coupon.getId());  //采用这种方式，考虑并发控制，后续仍需修改(乐观锁)
//
//            //3.新增一个用户券
//            saveUserCoupon(coupon, userId);
//
//            //4.更新兑换码状态和兑换人(如果需要)
//            //如果传的兑换券自增id不为null，则需要更新兑换码状态和兑换人
//            if (serialNum != null) {
//                exchangeCodeService.lambdaUpdate()
//                        .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
//                        .set(ExchangeCode::getUserId, userId)
//                        .eq(ExchangeCode::getId, serialNum)
//                        .update();
//            }
//        //}
//        //throw new RuntimeException("故意报错测试事务失效问题");
//    }
//
//    /**
//     * 分页查询我的优惠券
//     * @param query 用户优惠券查询参数
//     * @return 我的优惠券分页数据
//     */
//    public PageDTO<CouponVO> queryMyCouponPage(UserCouponQuery query) {
//        //1.获取当前登录用户id
//        Long userId = UserContext.getUser();
//
//        //2.分页查询我的优惠券
//        //表：user_coupon，条件：user_id、status(根据传的优惠券状态过滤)、分页查询
//        Page<UserCoupon> page = this.lambdaQuery()
//                .eq(UserCoupon::getUserId, userId)
//                .eq(UserCoupon::getStatus, query.getStatus())
//                //默认排序：优惠券有效期结束时间升序
//                .page(query.toMpPage(new OrderItem("term_end_time", true)));
//        List<UserCoupon> records = page.getRecords();
//        if (CollUtils.isEmpty(records)) {
//            return PageDTO.empty(page);
//        }
//
//        //3.获取优惠券的详细信息
//        //3.1.获取用户券关联的目标优惠券id
//        Set<Long> couponIds = records.stream().map(UserCoupon::getCouponId).collect(Collectors.toSet());
//
//        //3.2.根据优惠券id查询优惠券详细信息
//        //表：coupon，条件：id(优惠券id，主键)
//        List<Coupon> coupons = couponMapper.selectBatchIds(couponIds);
//
//        //4.封装vo返回
//        return PageDTO.of(page, BeanUtils.copyList(coupons, CouponVO.class));
//    }
//
//    /**
//     * 新增一个用户券
//     * @param coupon 优惠券
//     * @param userId 用户id
//     */
//    private void saveUserCoupon(Coupon coupon, Long userId) {
//        //1.设置用户券的基本信息
//        UserCoupon userCoupon = new UserCoupon();
//        userCoupon.setUserId(userId);
//        userCoupon.setCouponId(coupon.getId());
//
//        //2.设置用户券的有效期信息
//        LocalDateTime termBeginTime = coupon.getTermBeginTime();  //优惠券有效期开始时间
//        LocalDateTime termEndTime = coupon.getTermEndTime();  //优惠券有效期结束时间
//        //如果创建优惠券时选择的是优惠券有效期天数，就不会传优惠券有效期开始时间和结束时间
//        if (termBeginTime == null && termEndTime == null) {
//            termBeginTime = LocalDateTime.now();
//            termEndTime = termBeginTime.plusDays(coupon.getTermDays());
//        }
//        userCoupon.setTermBeginTime(termBeginTime);
//        userCoupon.setTermEndTime(termEndTime);
//
//        //3.新增一个用户券
//        this.save(userCoupon);
//    }
//}
