//package com.tianji.promotion.service.impl;
//
//import cn.hutool.core.bean.copier.CopyOptions;
//import com.baomidou.mybatisplus.core.metadata.OrderItem;
//import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
//import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
//import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
//import com.tianji.common.constants.MqConstants;
//import com.tianji.common.domain.dto.PageDTO;
//import com.tianji.common.exceptions.BadRequestException;
//import com.tianji.common.exceptions.BizIllegalException;
//import com.tianji.common.utils.BeanUtils;
//import com.tianji.common.utils.CollUtils;
//import com.tianji.common.utils.StringUtils;
//import com.tianji.common.utils.UserContext;
//import com.tianji.promotion.constants.PromotionConstants;
//import com.tianji.promotion.domain.dto.UserCouponDTO;
//import com.tianji.promotion.domain.po.Coupon;
//import com.tianji.promotion.domain.po.ExchangeCode;
//import com.tianji.promotion.domain.po.UserCoupon;
//import com.tianji.promotion.domain.query.UserCouponQuery;
//import com.tianji.promotion.domain.vo.CouponVO;
//import com.tianji.promotion.enums.ExchangeCodeStatus;
//import com.tianji.promotion.mapper.CouponMapper;
//import com.tianji.promotion.mapper.UserCouponMapper;
//import com.tianji.promotion.service.IExchangeCodeService;
//import com.tianji.promotion.service.IUserCouponService;
//import com.tianji.promotion.utils.CodeUtil;
//import com.tianji.promotion.utils.MyLock;
//import com.tianji.promotion.utils.MyLockStrategy;
//import com.tianji.promotion.utils.MyLockType;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.data.redis.core.StringRedisTemplate;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Transactional;
//
//import java.time.LocalDateTime;
//import java.util.List;
//import java.util.Map;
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
//public class UserCouponRCMQServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {
//
//    private final CouponMapper couponMapper;  //防止循环依赖
//    private final IExchangeCodeService exchangeCodeService;
//    private final StringRedisTemplate redisTemplate;
//    private final RabbitMqHelper mqHelper;
//
//    /**
//     * 领取优惠券
//     * @param id 优惠券id
//     */
//    //@Transactional
//    @MyLock(name = "lock:coupon:uid:{id}")  //自定义分布式锁改为对优惠券id加锁
//    public void receiveCoupon(Long id) {
//        //1.根据id查询优惠券信息，并做相关校验
//        //1.1.校验优惠券id是否为空
//        if (id == null) {
//            throw new BadRequestException("非法参数");
//        }
//        //1.2.根据id查询优惠券
//        //Coupon coupon = couponMapper.selectById(id);
//        Coupon coupon = queryCouponByCache(id);  //从Redis缓存中查询优惠券信息
//        //1.3.校验优惠券是否存在
//        if (coupon == null) {
//            throw new BadRequestException("优惠券不存在");
//        }
//        //1.4.校验优惠券状态
//        //走到这里说明从Redis缓存中查询到了优惠券，因为发放优惠券成功才会缓存，说明该优惠券一定是正在发放中的
//        //又由于缓存中没有status字段，所以这里不需要再校验优惠券状态，否则还会报错
////        if (coupon.getStatus() != CouponStatus.ISSUING) {
////            throw new BadRequestException("该优惠券状态不是正在发放中");
////        }
//        //1.5.校验优惠券发放时间
//        LocalDateTime now = LocalDateTime.now();
//        if (now.isBefore(coupon.getIssueBeginTime()) || now.isAfter(coupon.getIssueEndTime())) {
//            throw new BadRequestException("该优惠券已过期或未开始发放");
//        }
//        //1.6.校验优惠券库存
//        //if (coupon.getTotalNum() <= 0 || coupon.getIssueNum() >= coupon.getTotalNum())
//        //这里为了在Redis中少存一个issue_num字段，这里以后成功领取优惠券之后就让Redis中的total_num字段减1
//        //这样的话，total_num字段的意义就不再是之前的发放总数量，而是剩余可发放数量(库存)
//        if (coupon.getTotalNum() <= 0) {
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
//        /*//1.7.校验并生成一个用户券(通过Redisson实现分布式锁，自定义锁注解)
//        //封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(此处不需要)
//        //从AOP上下文中，获取当前类的代理对象
//        IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
//        //checkAndCreateUserCoupon(userId, coupon, null);  这种写法是调用原对象的方法
//        //这种写法调用代理对象的方法，方法是有事务处理的
//        userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon, null);*/
//        //1.7.统计已经领取数量
//        String userCouponKey = PromotionConstants.USER_COUPON_CACHE_KEY_PREFIX + id;  //prs:user:coupon:优惠券id
//        //increment代表本次领取后的已领数量(提前修改已领数量 + 1再校验)
//        Long increment = redisTemplate.opsForHash().increment(userCouponKey, userId.toString(), 1);
//        //1.8.校验是否超过限领数量
//        if (increment > coupon.getUserLimit()) {  //由于increment是加1之后的结果，所以此处只能判断大于(不能等于)
//            throw new BizIllegalException("该优惠券已超出每人限领数");
//        }
//        //1.9.修改优惠券的剩余可发放数量(库存) - 1
//        String couponKey = PromotionConstants.COUPON_CACHE_KEY_PREFIX + id;
//        redisTemplate.opsForHash().increment(couponKey, "totalNum", -1);
//
//        //2.发送消息到mq
//        //消息内容：userId、couponId(封装到UserCouponDTO中)
//        UserCouponDTO msg = new UserCouponDTO();
//        msg.setUserId(userId);
//        msg.setCouponId(id);
//        mqHelper.send(
//                MqConstants.Exchange.PROMOTION_EXCHANGE,
//                MqConstants.Key.COUPON_RECEIVE,
//                msg);
//    }
//
//    /**
//     * 从Redis缓存中查询优惠券信息
//     * 缓存的信息：优惠券id、领取开始时间、领取结束时间、发放总数量、每个人限领的数量
//     * @param id 优惠券id
//     * @return 优惠券信息
//     */
//    private Coupon queryCouponByCache(Long id) {
//        //1.拼接key
//        String key = PromotionConstants.COUPON_CACHE_KEY_PREFIX + id;
//
//        //2.从Redis缓存中获取数据
//        //entries(key)就是Redis中的GETALL指令，返回一个map，键是该key下所有的field，value是该field对应的value
//        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
//        Coupon coupon = BeanUtils.mapToBean(entries, Coupon.class, false, CopyOptions.create());
//        return coupon;
//    }
//
//    /**
//     * 兑换码兑换优惠券
//     * @param code 兑换码
//     */
//    //@Transactional
//    @MyLock(name = "lock:coupon:#{T(com.tianji.common.utils.UserContext).getUser()}")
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
//            /*//4.根据自增id主键查询兑换码，判断兑换码是否存在
//            ExchangeCode exchangeCode = exchangeCodeService.getById(serialNum);
//            if (exchangeCode == null) {
//                throw new BizIllegalException("该兑换码不存在");
//            }*/
//            //4.查询兑换码的对应优惠券id
//            Long couponId = exchangeCodeService.exchangeTargetId(serialNum);
//            if (couponId == null) {
//                throw new BizIllegalException("该兑换码对应的优惠券不存在，则该兑换码也不存在");
//            }
//
//            //5.从Redis缓存中查询优惠券信息
//            Coupon coupon = queryCouponByCache(couponId);
//
//            //6.判断兑换码是否过期(兑换码过期时间，就是优惠券的领取结束时间)
//            LocalDateTime now = LocalDateTime.now();
//            LocalDateTime expiredTime = coupon.getIssueEndTime();
//            if (now.isAfter(expiredTime)) {
//                throw new BizIllegalException("该兑换码已过期");
//            }
//
//            //6.查询用户id
//            Long userId = UserContext.getUser();
//            /*Coupon coupon = couponMapper.selectById(exchangeCode.getExchangeTargetId());
//            if (coupon == null) {
//                throw new BizIllegalException("该兑换码对应的优惠券不存在");
//            }*/
//
//            /*//7.校验并生成一个用户券
//            //封装校验优惠券的限领数量、更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(此处需要)
//            synchronized (userId.toString().intern()) {
//                //从AOP上下文中，获取当前类的代理对象
//                IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
//                //checkAndCreateUserCoupon(userId, coupon, null);  这种写法是调用原对象的方法
//                //这种写法调用代理对象的方法，方法是有事务处理的
//                userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon, serialNum);
//            }*/
//            //7.统计已经领取数量
//            String userCouponKey = PromotionConstants.USER_COUPON_CACHE_KEY_PREFIX + couponId;  //prs:user:coupon:优惠券id
//            //increment代表本次领取后的已领数量(提前修改已领数量 + 1再校验)
//            Long increment = redisTemplate.opsForHash().increment(userCouponKey, userId.toString(), 1);
//
//            //8.校验是否超过限领数量
//            if (increment > coupon.getUserLimit()) {  //由于increment是加1之后的结果，所以此处只能判断大于(不能等于)
//                throw new BizIllegalException("该优惠券已超出每人限领数");
//            }
//
//            //9.发送消息到mq
//            //消息内容：userId、couponId、serialNum(封装到UserCouponDTO中)
//            UserCouponDTO msg = new UserCouponDTO();
//            msg.setUserId(userId);
//            msg.setCouponId(couponId);
//            msg.setSerialNum((int) serialNum);
//            mqHelper.send(
//                    MqConstants.Exchange.PROMOTION_EXCHANGE,
//                    MqConstants.Key.COUPON_EXCHANGE,
//                    msg);
//        }catch (Exception e) {
//            //10.将兑换码的状态重置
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
//    @Transactional  //事务默认的执行顺序就是比较靠后的，所以这里不改也是先锁再事务，最保险就是在切面类实现Ordered
//    //自定义锁注解，代码侵入性低。锁和事务都是注解，要保证先获取锁，再开启事务
//    //可以在注解上指定要使用的锁和获取锁失败的策略
//    @MyLock(name = "lock:coupon:uid:{userId}",
//            lockType = MyLockType.RE_ENTRANT_LOCK,
//            lockStrategy = MyLockStrategy.FAIL_AFTER_RETRY_TIMEOUT)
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
//            int result = couponMapper.incrIssueNum(coupon.getId());  //采用这种方式，考虑并发控制，后续仍需修改(乐观锁)
//            if (result == 0) {
//                throw new BizIllegalException("该优惠券已发放完");
//            }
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
//     * 监听到mq消息后异步生成一个用户券
//     * 改进前：就是原来的checkAndCreateUserCoupon(将校验优惠券的限领数量和生成用户券的逻辑放在一起)
//     * 改进后：利用Redis缓存完成校验优惠券的限领数量(在领取优惠券方法中)，利用mq异步实现生成一个用户券(分离这两个逻辑)
//     * 封装更新优惠券的已领取数量 + 1、新增一个用户券、更新兑换码状态和兑换人(如果需要)
//     * @param msg 监听到的mq消息(来自领取优惠券/兑换码兑换优惠券)
//     * 如果msg中serialNum不为null，则说明msg来自兑换码兑换优惠券，那么需要更新兑换码状态和兑换人
//     * 注解：自定义锁注解解决的是优惠券超出限领数的超卖问题，由于改进后把校验优惠券限领数量和生成一个用户券进行了分离
//     *      所以自定义锁注解要加到领取优惠券的方法上，本方法只需要加@Transactional注解即可
//     */
//    @Transactional
//    public void createUserCouponAfterMQMessage(UserCouponDTO msg) {
//        //1.从db中查询优惠券信息
//        Coupon coupon = couponMapper.selectById(msg.getCouponId());
//        if (coupon == null) {
//            return;  //这里是消费mq消息，如果报错就会重试，所以直接返回即可
//        }
//
//        //2.更新优惠券的已发放数量 + 1
//        int result = couponMapper.incrIssueNum(coupon.getId());
//        if (result == 0) {
//            //throw new BizIllegalException("该优惠券已发放完");
//            return;
//        }
//
//        //3.新增一个用户券
//        saveUserCoupon(coupon, msg.getUserId());
//
//        //4.更新兑换码状态和兑换人(如果需要)
//        //如果传的msg中兑换券自增id不为null，则需要更新兑换码状态和兑换人
//        if (msg.getSerialNum() != null) {
//            exchangeCodeService.lambdaUpdate()
//                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
//                    .set(ExchangeCode::getUserId, msg.getUserId())
//                    .eq(ExchangeCode::getId, msg.getSerialNum())
//                    .update();
//        }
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
