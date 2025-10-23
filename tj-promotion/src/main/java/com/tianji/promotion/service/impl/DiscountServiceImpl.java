package com.tianji.promotion.service.impl;

import com.tianji.api.dto.promotion.CouponDiscountDTO;
import com.tianji.api.dto.promotion.OrderCouponDTO;
import com.tianji.api.dto.promotion.OrderCourseDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.ICouponScopeService;
import com.tianji.promotion.service.IDiscountService;
import com.tianji.promotion.strategy.discount.Discount;
import com.tianji.promotion.strategy.discount.DiscountStrategy;
import com.tianji.promotion.utils.PermuteUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DiscountServiceImpl implements IDiscountService {

    private final UserCouponMapper userCouponMapper;
    private final ICouponScopeService couponScopeService;
    private final Executor discountSolutionExecutor;

    /**
     * 查询可用优惠券方案
     * @param orderCourses 订单中的课程信息
     * @return 订单的可用优惠券及折扣信息(可用优惠券方案集合)
     * 该方法是给tj-trade服务远程调用使用的
     */
    public List<CouponDiscountDTO> findDiscountSolution(List<OrderCourseDTO> orderCourses) {
        //1.查询当前用户所有可用的优惠券
        //表：coupon和user_coupon，条件：user_id、status=1
        //查哪些字段：优惠券的规则(类型、是否限定作用范围、门槛、折扣值、最大折扣值)、优惠券id、用户券id
        //coupon和user_coupon表的联合查询，必须手写SQL语句。查询的结果大部分都是Coupon中的字段，因此用Coupon对象接收
        //用户券id也需要返回，改为用Coupon的creater字段来接收，因此查询时需要将UserCoupon的id起别名为creater
        List<Coupon> coupons = userCouponMapper.queryMyCoupns(UserContext.getUser());
        if (CollUtils.isEmpty(coupons)) {
            return Collections.emptyList();
        }
        log.debug("用户的优惠券共有：{}张", coupons.size());
        for (Coupon coupon : coupons) {
            log.debug("优惠券规则：{}，优惠券信息：{}",
                    DiscountStrategy.getDiscount(coupon.getDiscountType()).getRule(coupon)
                    , coupon);
        }

        //2.初筛可用优惠券
        //2.1.计算订单的总金额(对courses的price累加)
        int totalAmount = orderCourses.stream().mapToInt(OrderCourseDTO::getPrice).sum();
        log.debug("订单总金额：{}", totalAmount);
        //2.2.校验优惠券是否可用
        /*传统写法
        List<Coupon> availableCoupons = new ArrayList<>();  //可用优惠券集合
        for (Coupon coupon : coupons) {
            //通过策略工厂获取对应的策略，调用canUse方法判断优惠券是否可用
            boolean flag = DiscountStrategy.getDiscount(coupon.getDiscountType()).canUse(totalAmount, coupon);
            if (flag) {
                availableCoupons.add(coupon);
            }
        }*/
        //stream流写法
        List<Coupon> availableCoupons = coupons.stream()  //可用优惠券集合
                .filter(coupon ->  //通过策略工厂获取对应的策略，调用canUse方法判断优惠券是否可用
                        DiscountStrategy.getDiscount(coupon.getDiscountType()).canUse(totalAmount, coupon))
                .collect(Collectors.toList());
        if (CollUtils.isEmpty(availableCoupons)) {
            return Collections.emptyList();
        }
        log.debug("经过初筛之后，还有：{}张", availableCoupons.size());
        for (Coupon coupon : availableCoupons) {
            log.debug("优惠券规则：{}，优惠券信息：{}",
                    DiscountStrategy.getDiscount(coupon.getDiscountType()).getRule(coupon)
                    , coupon);
        }

        //3.细筛(需要考虑优惠券的限定范围)，排列组合出所有优惠方案(包含多券组合使用和单券使用)
        Map<Coupon, List<OrderCourseDTO>> availableCouponMap = findAvailableCoupon(availableCoupons, orderCourses);
        if (CollUtils.isEmpty(availableCouponMap)) {
            return Collections.emptyList();
        }
        availableCoupons = new ArrayList<>(availableCouponMap.keySet());  //真正的可用优惠券集合
        log.debug("经过细筛之后，还有：{}张", availableCoupons.size());
        Set<Map.Entry<Coupon, List<OrderCourseDTO>>> entries = availableCouponMap.entrySet();
        for (Map.Entry<Coupon, List<OrderCourseDTO>> entry : entries) {
            log.debug("细筛之后优惠券规则：{}，优惠券信息：{}",
                    DiscountStrategy.getDiscount(entry.getKey().getDiscountType()).getRule(entry.getKey())
                    , entry.getKey());
            List<OrderCourseDTO> value = entry.getValue();
            for (OrderCourseDTO orderCourseDTO : value) {
                log.debug("可用课程信息：{}", orderCourseDTO);
            }
        }
        //排列组合出所有优惠方案(包含多券组合使用和单券使用)
        List<List<Coupon>> solutions = PermuteUtil.permute(availableCoupons);
        for (Coupon availableCoupon : availableCoupons) {
            solutions.add(List.of(availableCoupon));  //添加单券使用的优惠方案
        }
        log.debug("排列组合后的方案共有：{}个", solutions.size());
        for (List<Coupon> solution : solutions) {
            List<Long> cids = solution.stream().map(Coupon::getId).collect(Collectors.toList());
            log.debug("{}", cids);
        }
        /**
         * 排列组合后的方案共有：4个
         * [1979208244376678402, 1979765706406252546]
         * [1979765706406252546, 1979208244376678402]
         * [1979208244376678402]
         * [1979765706406252546]
         */

        //4.计算每种方案的优惠信息
        /*log.debug("开始计算每种方案的优惠信息");
        List<CouponDiscountDTO> dtos = new ArrayList<>();
        for (List<Coupon> solution : solutions) {
            CouponDiscountDTO dto = calculateSolutionDiscount(availableCouponMap, orderCourses, solution);
            log.debug("该方案最终优惠金额：{}，方案中使用的优惠券id有：{}，规则有：{}",
                    dto.getDiscountAmount(), dto.getIds(), dto.getRules());
            dtos.add(dto);
        }*/

        //5.使用多线程改造第4步，并行计算每种方案的优惠信息(CompleteableFuture并发计算)
        log.debug("多线程计算每种方案的优惠信息");
        //List<CouponDiscountDTO> dtos = new ArrayList<>();
        //5.1.定义方案的优惠信息集合，使用线程安全的集合synchronizedList，ArrayList不是线程安全的
        List<CouponDiscountDTO> dtos = Collections.synchronizedList(new ArrayList<>(solutions.size()));
        //5.2.定义一个计数器，大小是方案的数量
        CountDownLatch latch = new CountDownLatch(solutions.size());
        for (List<Coupon> solution : solutions) {
            //5.3.使用CompleteableFuture，多线程并发计算每种方案的优惠信息
            CompletableFuture.supplyAsync(
                    () -> calculateSolutionDiscount(availableCouponMap, orderCourses, solution),
                    discountSolutionExecutor
            ).thenAccept(dto -> {
                log.debug("该方案最终优惠金额：{}，方案中使用的优惠券id有：{}，规则有：{}",
                        dto.getDiscountAmount(), dto.getIds(), dto.getRules());
                //5.4.将当前方案的优惠信息添加到集合中
                dtos.add(dto);
                latch.countDown();  //计数器减1
            });
        }
        try {
            //5.5.等待所有任务完成
            latch.await(2, TimeUnit.SECONDS);  //超时时间为2秒(主线程最多阻塞2秒)
        } catch (InterruptedException e) {
            log.error("多线程计算每种方案的优惠信息报错了", e);
        }

        //6.筛选出最优解
        return findBestSolution(dtos);
    }

    /**
     * 根据券方案计算订单优惠明细
     * @param orderCouponDTO 订单中课程及优惠券信息
     * @return 订单优惠明细
     */
    public CouponDiscountDTO queryDiscountDetailByOrder(OrderCouponDTO orderCouponDTO) {
        // 1.查询用户优惠券
        List<Long> userCouponIds = orderCouponDTO.getUserCouponIds();
        List<Coupon> coupons = userCouponMapper.queryCouponByUserCouponIds(userCouponIds, UserCouponStatus.UNUSED);
        if (CollUtils.isEmpty(coupons)) {
            return null;
        }
        // 2.查询优惠券对应课程
        Map<Coupon, List<OrderCourseDTO>> availableCouponMap = findAvailableCoupon(coupons, orderCouponDTO.getCourseList());
        if (CollUtils.isEmpty(availableCouponMap)) {
            return null;
        }
        // 3.查询优惠券规则
        return calculateSolutionDiscount(availableCouponMap, orderCouponDTO.getCourseList(), coupons);
    }

    /**
     * 筛选出最优解
     * @param solutions 方案集合
     * @return 方案最优解
     */
    private List<CouponDiscountDTO> findBestSolution(List<CouponDiscountDTO> solutions) {
        //1.创建两个map，map1记录券id组合和优惠方案，map2记录优惠金额和优惠方案
        //map1：用券相同时，保留优惠金额最高的方案，map2：金额相同时，保留用券最少的方案
        Map<String, CouponDiscountDTO> moreDiscountMap = new HashMap<>();
        Map<Integer, CouponDiscountDTO> lessCouponMap = new HashMap<>();

        //2.循环每一个方案，向map1中记录用券相同时，保留优惠金额最高的方案，向map2中记录金额相同时，保留用券最少的方案
        for (CouponDiscountDTO solution : solutions) {
            //2.1.对优惠券ids升序，转字符串，然后以逗号拼接
            String ids = solution.getIds().stream()
                    .sorted(Comparator.comparing(Long::longValue))
                    .map(String::valueOf).collect(Collectors.joining(","));

            //2.2.从moreDiscountMap中取旧的记录，在用券相同的情况下进行判断
            //如果旧方案的优惠金额 >= 当前方案的优惠金额，则忽略当前方案继续处理下一个方案
            CouponDiscountDTO old = moreDiscountMap.get(ids);
            if (old != null && old.getDiscountAmount() >= solution.getDiscountAmount()) {
                continue;
            }

            //2.3.从lessCouponMap中取旧的记录，在金额相同情况下进行判断
            //如果旧方案的用券数量 <= 当前方案的用券数量，则忽略当前方案继续处理下一个方案
            old = lessCouponMap.get(solution.getDiscountAmount());  //直接覆盖上面的old
            int newSize = solution.getIds().size();  //当前方案的用券数量
            if (old != null && newSize > 1 && old.getIds().size() <= newSize) {
                continue;
            }

            //2.4.添加更优方案到map中
            moreDiscountMap.put(ids, solution);  //说明当前方案更优
            lessCouponMap.put(solution.getDiscountAmount(), solution);  //说明当前方案更优
        }

        //3.求map1和map2的交集
        Collection<CouponDiscountDTO> bestSolutions = CollUtils
                .intersection(moreDiscountMap.values(), lessCouponMap.values());

        //4.对最终的方案结果，按优惠金额从高到低排序(倒序)
        return bestSolutions.stream()
                .sorted(Comparator.comparingInt(CouponDiscountDTO::getDiscountAmount).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 计算每种方案的优惠信息
     * @param availableCouponMap 优惠券和可用课程的映射集合
     * @param orderCourses 订单中的课程信息
     * @param solution 当前方案
     * @return 当前方案的优惠信息
     */
    private CouponDiscountDTO calculateSolutionDiscount(Map<Coupon, List<OrderCourseDTO>> availableCouponMap,
                                                        List<OrderCourseDTO> orderCourses,
                                                        List<Coupon> solution) {
        //1.创建方案结果dto对象
        CouponDiscountDTO dto = new CouponDiscountDTO();

        //2.初始化商品id和商品优惠明细的映射，初始折扣明细全部设置为0
        //设置map结构，key为商品的id，value为该商品对应的优惠明细
        Map<Long, Integer> detailMap = orderCourses.stream()
                .collect(Collectors.toMap(OrderCourseDTO::getId, orderCourseDTO -> 0));
        dto.setDiscountDetail(detailMap);

        //3.计算该方案的优惠信息
        //3.1.循环遍历方案中的优惠券
        for (Coupon coupon : solution) {
            //3.2.获取该优惠券对应的可用课程
            List<OrderCourseDTO> availableCourses = availableCouponMap.get(coupon);

            //3.3.计算可用课程的总金额(原始商品价格 - 目前该商品的优惠明细)
            int totalAmount = availableCourses.stream()
                    .mapToInt(value -> value.getPrice() - detailMap.get(value.getId()))
                    .sum();

            //3.4.判断该优惠券是否可用
            Discount discount = DiscountStrategy.getDiscount(coupon.getDiscountType());
            if (!discount.canUse(totalAmount, coupon)) {
                continue;  //该优惠券不可用，跳出循环，继续处理下一个券
            }

            //3.5.计算该优惠券使用后的总优惠值
            int discountAmount = discount.calculateDiscount(totalAmount, coupon);

            //3.6.计算每个商品的优惠明细，更新到detailMap中
            //按照商品价格在总价中的比例计算优惠明细，最后一个商品则用总优惠值减去之前的商品的优惠明细
            calculateDiscountDetails(detailMap, availableCourses, totalAmount, discountAmount);

            //3.7.累加每一个优惠券的优惠明细，赋值给方案结果dto对象(当前方案的最终优惠金额)
            //只要执行到这一步，就意味着该优惠券是生效的，将该优惠券信息添加到方案结果dto对象中
            dto.getIds().add(coupon.getId());
            dto.getRules().add(discount.getRule(coupon));
            dto.setDiscountAmount(dto.getDiscountAmount() + discountAmount);//不能覆盖，所有生效优惠券累加的结果
        }
        return dto;
    }

    /**
     * 计算每个商品的优惠明细，更新到detailMap中
     * @param detailMap 商品id和商品优惠明细的映射
     * @param availableCourses 该优惠券的可用课程
     * @param totalAmount 可用课程的总金额(原始商品价格 - 目前该商品的优惠明细)
     * @param discountAmount 该优惠券使用之后的总优惠值
     * 目的：在优惠券使用后，计算每个商品的折扣明细
     * 计算规则：按照商品价格在总价中的比例计算优惠明细，最后一个商品则用总优惠值减去之前的商品的优惠明细
     */
    private void calculateDiscountDetails(Map<Long, Integer> detailMap,
                                          List<OrderCourseDTO> availableCourses,
                                          int totalAmount,
                                          int discountAmount) {
        //1.循环遍历该优惠券的可用课程(可用商品)
        int times = 0;  //代表已处理的课程数量(已处理的可用商品数量)
        int remainDiscount = discountAmount;  //代表剩余的优惠金额
        for (OrderCourseDTO availableCourse : availableCourses) {
            //2.计算该商品的优惠明细
            times++;
            int discountDetail = 0;  //代表该商品的优惠明细
            if (times == availableCourses.size()) {
                //说明是最后一个课程(最后一个可用商品)，用总优惠值减去之前的商品的优惠明细
                discountDetail = remainDiscount;
            }else {
                //否则，按照商品价格在总价中的比例计算优惠明细
                //此处先乘再除，否则先除下取整结果为0
                discountDetail = availableCourse.getPrice() * discountAmount / totalAmount;
                remainDiscount -= discountDetail;
            }

            //3.将商品的优惠明细更新到detailMap中(优惠明细是累加不是覆盖)
            detailMap.put(availableCourse.getId(), discountDetail + detailMap.get(availableCourse.getId()));
        }
    }

    /**
     * 细筛，查询每一个优惠券使用范围内的课程
     * @param availableCoupons 初筛之后的可用优惠券
     * @param orderCourses 订单中的课程信息
     * @return Map<Coupon, List<OrderCourseDTO>>，键是优惠券，值是该优惠券使用范围内的课程
     */
    private Map<Coupon, List<OrderCourseDTO>> findAvailableCoupon(List<Coupon> availableCoupons,
                                                                  List<OrderCourseDTO> orderCourses) {
        Map<Coupon, List<OrderCourseDTO>> map = new HashMap<>();
        //1.循环遍历初筛之后的可用优惠券集合
        for (Coupon availableCoupon : availableCoupons) {
            //2.找出每一个优惠券的可用课程
            List<OrderCourseDTO> availableCourses = orderCourses;
            //2.1.判断优惠券是否限定了范围(availableCoupon.getSpecific为true代表限定了范围)
            if (availableCoupon.getSpecific()) {
                //2.2.查询该优惠券的限定范围
                //表：coupon_scope，条件：coupon_id
                List<CouponScope> scopeList = couponScopeService.lambdaQuery()
                        .eq(CouponScope::getCouponId, availableCoupon.getId())
                        .list();
                //2.3.得到限定范围对应的分类id集合
                List<Long> bizIds = scopeList.stream()
                        .map(CouponScope::getBizId).collect(Collectors.toList());
                //2.4.从orderCourses订单的所有课程集合中，筛选该分类id内的课程
                availableCourses = orderCourses.stream()
                        .filter(orderCourseDTO -> bizIds.contains(orderCourseDTO.getCateId()))
                        .collect(Collectors.toList());
            }
            if (CollUtils.isEmpty(availableCourses)) {
                continue;  //当前优惠券限定了范围，但是订单中没有该分类id的课程，则该优惠券不可用。跳过，处理下一个券
            }

            //3.计算该优惠券可用课程的总金额
            int totalAmount = availableCourses.stream().mapToInt(OrderCourseDTO::getPrice).sum();

            //4.判断该优惠券是否可用，如果可用添加到map中
            Discount discount = DiscountStrategy.getDiscount(availableCoupon.getDiscountType());
            if (discount.canUse(totalAmount, availableCoupon)) {
                map.put(availableCoupon, availableCourses);
            }
        }
        return map;
    }
}