package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.cache.CategoryCache;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.*;
import com.tianji.promotion.constants.PromotionConstants;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponScopeVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.enums.ObtainType;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.service.ICouponScopeService;
import com.tianji.promotion.service.ICouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 优惠券的规则信息 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-10-10
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    private final ICouponScopeService couponScopeService;  //优惠券的限定范围的业务类
    private final IExchangeCodeService exchangeCodeService;  //兑换码的业务类
    private final CategoryCache categoryCache;
    private final IUserCouponService userCouponService;
    private final StringRedisTemplate redisTemplate;

    /**
     * 新增优惠券-管理端
     * @param dto 优惠券表单数据
     */
    @Transactional
    public void saveCoupon(CouponFormDTO dto) {
        //1.保存优惠券到coupon表
        //1.1.dto转po
        Coupon coupon = BeanUtils.copyBean(dto, Coupon.class);
        //1.2.保存优惠券
        this.save(coupon);

        //2.判断是否限制了范围
        //2.1.dto.getSpecific如果为false，则不需要处理限定范围相关数据，到这直接return即可
        if (!dto.getSpecific()) {
            return;  //没有限定优惠券的使用范围
        }
        //2.2.如果为true，则需要校验dto.getScopes是否为空
        List<Long> scopes = dto.getScopes();
        if (CollUtils.isEmpty(scopes)) {
            throw new BadRequestException("限定的范围：分类id集合不能为空");
        }

        //3.保存优惠券的限定范围到coupon_scope表(批量新增)
        /*ArrayList<CouponScope> couponScopesList = new ArrayList<>();
        for (Long scope : scopes) {
            CouponScope couponScope = new CouponScope();
            couponScope.setCouponId(coupon.getId());
            couponScope.setBizId(scope);
            couponScope.setType(1);
            couponScopesList.add(couponScope);
        }*/
        //用stream流写出更优雅的代码
        List<CouponScope> couponScopesList = scopes
                .stream()
                .map(aLong -> new CouponScope().setCouponId(coupon.getId()).setBizId(aLong).setType(1))
                .collect(Collectors.toList());
        couponScopeService.saveBatch(couponScopesList);
    }

    /**
     * 分页查询优惠券列表-管理端
     * @param query 优惠券查询参数
     * @return 优惠券分页数据
     */
    public PageDTO<CouponPageVO> queryCouponByPage(CouponQuery query) {
        //1.分页查询优惠券列表
        //表：coupon，条件：折扣类型、优惠券状态、优惠券名称(模糊查询)都是可传可不传，分页
        Page<Coupon> page = this.lambdaQuery()
                .eq(query.getType() != null, Coupon::getDiscountType, query.getType())
                .eq(query.getStatus() != null, Coupon::getStatus, query.getStatus())
                .like(StringUtils.isNotBlank(query.getName()), Coupon::getName, query.getName())
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<Coupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);  //如果列表为空，返回空的PageDTO对象
        }

        //2.封装vo返回
        List<CouponPageVO> voList = BeanUtils.copyList(records, CouponPageVO.class);
        return PageDTO.of(page, voList);
    }

    /**
     * 发放优惠券
     * @param id 优惠券id
     * @param dto 优惠券发放的表单实体(其实这里面也包含优惠券id)
     */
    @Transactional
    public void issueCoupon(Long id, CouponIssueFormDTO dto) {
        log.debug("发放优惠券的线程名：{}", Thread.currentThread().getName());
        //1.校验优惠券id
        if (id == null || !id.equals(dto.getId())) {
            throw new BadRequestException("非法参数或优惠券id不一致");
        }

        //2.根据id查询优惠券
        Coupon coupon = this.getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }

        //3.校验优惠券状态，只有待发放和暂停状态才能发放
        if (coupon.getStatus() != CouponStatus.DRAFT && coupon.getStatus() != CouponStatus.PAUSE) {
            throw new BizIllegalException("只有待发放和暂停中的优惠券才能发放");
        }

        //4.修改优惠券的(领取开始时间、领取结束时间)，(使用有效期开始时间、使用有效期结束时间、有效天数)，状态
        //如果前端发送方式选择立即发放 -> 只传领取结束时间，选择定时发放 -> 领取开始时间和领取结束时间都传
        //如果前端使用限制方式选择固定天数 -> 只传有效天数，选择固定时间段 -> 只传使用有效期开始时间、使用有效期结束时间
        //4.1.判断优惠券是否立刻发放
        LocalDateTime now = LocalDateTime.now();
        boolean isBeginIssue = dto.getIssueBeginTime() == null  //isBeginIssue代表优惠券是否立刻发放
                //实际前端是限制了领取开始时间必须大于当前时间的，所以这里只是健壮性补充一下
                || !dto.getIssueBeginTime().isAfter(now);
        //4.2.根据isBeginIssue进行修改
        //方式一(手动给所有属性赋值)：
        /*coupon.setIssueEndTime(dto.getIssueEndTime());  //领取结束时间是必传的
        coupon.setTermDays(dto.getTermDays());  //Term相关的三个属性都是直接赋值，因为没传就照样赋null即可
        coupon.setTermBeginTime(dto.getTermBeginTime());
        coupon.setTermEndTime(dto.getTermEndTime());
        if (isBeginIssue) {
            coupon.setIssueBeginTime(now);
            coupon.setStatus(CouponStatus.ISSUING);  //如果是立刻发放，优惠券状态需要修改为进行中
        }else {
            coupon.setIssueBeginTime(dto.getIssueBeginTime());
            coupon.setStatus(CouponStatus.UN_ISSUE);  //如果不是立刻发放，优惠券状态需要修改为未开始
        }*/
        //方式二(拷贝属性再部分修改)：
        Coupon tmp = BeanUtils.copyBean(dto, Coupon.class);
        if (isBeginIssue) {
            tmp.setIssueBeginTime(now);
            tmp.setStatus(CouponStatus.ISSUING);
        }else {
            tmp.setStatus(CouponStatus.UN_ISSUE);
        }

        //5.更新优惠券
        this.updateById(tmp);

        //6.如果优惠券是立刻发放，将优惠券信息缓存到Redis中
        //缓存的信息：优惠券id、领取开始时间、领取结束时间、发放总数量、每个人限领的数量，结构：Hash
        if (isBeginIssue) {
            /*String key = PromotionConstants.COUPON_CACHE_KEY_PREFIX + id;  //prs:coupon:优惠券id
            redisTemplate.opsForHash().put(key, "issueBeginTime", String.valueOf(DateUtils.toEpochMilli(now)));
            redisTemplate.opsForHash().put(key, "issueEndTime", String.valueOf(DateUtils.toEpochMilli(dto.getIssueEndTime())));
            redisTemplate.opsForHash().put(key, "totalNum", String.valueOf(coupon.getTotalNum()));
            redisTemplate.opsForHash().put(key, "userLimit", String.valueOf(coupon.getUserLimit()));*/

            /*Map<String, String> map = new HashMap<>();
            map.put("issueBeginTime", String.valueOf(DateUtils.toEpochMilli(now)));
            map.put("issueEndTime", String.valueOf(DateUtils.toEpochMilli(dto.getIssueEndTime())));
            map.put("totalNum", String.valueOf(coupon.getTotalNum()));
            map.put("userLimit", String.valueOf(coupon.getUserLimit()));
            redisTemplate.opsForHash().putAll(key, map);*/
            coupon.setIssueBeginTime(tmp.getIssueBeginTime());
            coupon.setIssueEndTime(tmp.getIssueEndTime());
            cacheCouponInfo(coupon);
        }

        //7.如果优惠券的推广方式是指定发放，且优惠券之前的状态是待发放(暂停重新发放不需要重新生成兑换码)，需要生成兑换码
        if (coupon.getObtainWay() == ObtainType.ISSUE && coupon.getStatus() == CouponStatus.DRAFT) {
            //兑换码的过期时间，就是优惠券的领取结束时间。该时间是前端传的，封装到了tmp当中
            coupon.setIssueEndTime(tmp.getIssueEndTime());
            exchangeCodeService.asyncGenerateExchangeCode(coupon);  //异步生成兑换码
        }
    }

    /**
     * 根据id修改优惠券
     * @param id 优惠券id
     * @param dto 优惠券表单数据
     */
    @Transactional
    public void updateCouponById(Long id, CouponFormDTO dto) {
        //1.校验优惠券id
        if (id == null || !id.equals(dto.getId())) {
            throw new BadRequestException("非法参数或优惠券id不一致");
        }

        //2.根据id查询优惠券
        Coupon coupon = this.getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }

        //3.校验优惠券状态，只有待发放状态才能修改
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BizIllegalException("只有待发放的优惠券才能修改");
        }

        //4.将dto转成po
        Coupon updateCoupon = BeanUtils.copyBean(dto, Coupon.class);

        //5.更新优惠券
        this.updateById(updateCoupon);

        //6.更新优惠券的限定范围(如果需要)
        //6.1.如果之前有限定范围，先删除旧的限定范围(恰好实现了之前有限定范围，但是更新没有限定范围的逻辑)
        if (coupon.getSpecific()) {
            couponScopeService.remove(new QueryWrapper<CouponScope>().eq("coupon_id", id));
        }
        //6.2.判断是否需要更新限定范围
        if (dto.getSpecific()) {
            //6.3.校验用于更新的dto.getScopes是否为空
            List<Long> scopes = dto.getScopes();
            if (CollUtils.isEmpty(scopes)) {
                throw new BadRequestException("更新限定的范围：分类id集合不能为空");
            }
            //6.4.保存新的优惠券的限定范围到coupon_scope表(批量新增)
            List<CouponScope> couponScopesList = scopes
                    .stream()
                    .map(aLong -> new CouponScope().setCouponId(coupon.getId()).setBizId(aLong).setType(1))
                    .collect(Collectors.toList());
            couponScopeService.saveBatch(couponScopesList);
        }
    }

    /**
     * 根据id删除优惠券
     * @param id 优惠券id
     */
    @Transactional
    public void deleteCouponById(Long id) {
        //1.根据id查询优惠券
        Coupon coupon = this.getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }

        //2.校验优惠券状态，只有待发放状态才能删除
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BizIllegalException("只有待发放的优惠券才能删除");
        }

        //3.删除优惠券
        this.removeById(id);

        //4.删除优惠券的限定范围
        if (!coupon.getSpecific()) {
            return;  //如果优惠券没有限定范围，就直接结束返回
        }
        couponScopeService.remove(new QueryWrapper<CouponScope>().eq("coupon_id", id));
    }

    /**
     * 根据id查询优惠券详细信息
     * @param id 优惠券id
     * @return 优惠券详细信息
     */
    public CouponDetailVO queryCouponById(Long id) {
        //1.查询优惠券基础数据
        //表：coupon，查询条件：id
        Coupon coupon = this.getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }

        //2.将Coupon转成CouponDetailVO
        CouponDetailVO vo = BeanUtils.copyBean(coupon, CouponDetailVO.class);
        if (vo == null || !coupon.getSpecific()) {
            return vo;  //vo不存在或者没有限定范围，就直接结束返回
        }

        //3.查询优惠券的限定范围
        //表：coupon_scope，条件：coupon_id(就是传进来的参数id)
        List<CouponScope> scopes = couponScopeService.lambdaQuery().eq(CouponScope::getCouponId, id).list();
        if (CollUtils.isEmpty(scopes)) {
            return vo;
        }

        //4.将List<CouponScope>转成List<CouponScopeVO>
        List<CouponScopeVO> scopeVOS = scopes.stream()
                .map(CouponScope::getBizId)
                .map(cateId -> new CouponScopeVO(cateId, categoryCache.getNameByLv3Id(cateId)))
                .collect(Collectors.toList());

        //5.补全CouponDetailVO的限定范围数据并返回
        vo.setScopes(scopeVOS);
        return vo;
    }

    /**
     * 批量发放优惠券
     * @param needIssueCoupons 优惠券列表
     */
    public void issueCouponBatch(List<Coupon> needIssueCoupons) {
        //1.更新列表中所有优惠券的状态为发放中
        for (Coupon coupon : needIssueCoupons) {
            coupon.setStatus(CouponStatus.ISSUING);
        }

        //2.批量更新优惠券状态
        //发放优惠券时已经把大部分操作完成，所以这里只需要更新优惠券状态
        this.updateBatchById(needIssueCoupons);
    }

    /**
     * 批量结束发放优惠券
     * @param needEndCoupons 需要结束发放的优惠券列表
     */
    public void endCouponBatch(List<Coupon> needEndCoupons) {
        //1.更新列表中所有优惠券的状态为已结束
        for (Coupon coupon : needEndCoupons) {
            coupon.setStatus(CouponStatus.FINISHED);
        }

        //2.批量更新优惠券状态
        //发放优惠券时已经把大部分操作完成，所以这里只需要更新优惠券状态
        this.updateBatchById(needEndCoupons);
    }

    /**
     * 根据id暂停发放优惠券
     * @param id 优惠券id
     */
    public void pauseIssueCouponById(Long id) {
        //1.根据id查询优惠券
        Coupon coupon = this.getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }

        //2.校验优惠券状态，只有未开始和发放中的优惠券才能暂停发放
        if (coupon.getStatus() != CouponStatus.UN_ISSUE && coupon.getStatus() != CouponStatus.ISSUING) {
            throw new BizIllegalException("只有未开始和发放中的优惠券才能暂停发放");
        }

        //3.更新优惠券状态为暂停
        this.lambdaUpdate()
                .eq(Coupon::getId, id)
                .set(Coupon::getStatus, CouponStatus.PAUSE)
                .in(Coupon::getStatus, CouponStatus.UN_ISSUE, CouponStatus.ISSUING)
                .update();

        //4.删除Redis中的优惠券信息缓存
        redisTemplate.delete(PromotionConstants.COUPON_CACHE_KEY_PREFIX + id);
    }

    /**
     * 查询发放中的优惠券列表-用户端
     * @return 发放中的优惠券列表
     */
    public List<CouponVO> queryIssuingCoupons() {
        //1.查询发放中的优惠券列表
        //表：coupon，条件：发放中、手动领取
        List<Coupon> couponList = this.lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.ISSUING)
                .eq(Coupon::getObtainWay, ObtainType.PUBLIC)
                .list();
        if (CollUtils.isEmpty(couponList)) {
            return CollUtils.emptyList();
        }

        //2.查询用户券相关信息
        //表：user_coupon，条件：当前用户、发放中的优惠券id
        //2.1.查询当前用户针对发放中的优惠券领取记录
        //user_coupon表中的status代表的是优惠券的使用状态，而发送中是优惠券配置状态是coupon表中的status字段
        //所以这里拿上面查询到的发放中的优惠券列表通过stream流将它们的id取为集合，然后在user_coupon表中查询通过in来实现
        Set<Long> couponIds = couponList.stream().map(Coupon::getId).collect(Collectors.toSet());
        List<UserCoupon> list = userCouponService.lambdaQuery()
                .eq(UserCoupon::getUserId, UserContext.getUser())
                .in(UserCoupon::getCouponId, couponIds)
                .list();

        /*//传统写法
        Map<Long, Long> issueMap = new HashMap<>();  //键代表用户已领取优惠券的id，值代表已领取数量
        for (UserCoupon userCoupon : list) {
            Long num = issueMap.get(userCoupon.getCouponId());  //尝试查看当前map记录的当前优惠券的已领取数量
            if (num == null) {
                issueMap.put(userCoupon.getCouponId(), 1L);  //如果map里面没有领取数量的记录，则添加数量为1
            } else {
                issueMap.put(userCoupon.getCouponId(), num + 1);  //如果map里面有领取数量的记录，则将数量加1
            }
        }*/

        //2.2.统计当前用户针对每一个券的已领取数量
        //stream优化写法
        Map<Long, Long> redeemedMap = list.stream()
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));
        //2.3.统计当前用户针对每一个券的已领取且未使用数量
        Map<Long, Long> unusedMap = list.stream()
                .filter(c -> c.getStatus() == UserCouponStatus.UNUSED)
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));

        //3.po转vo返回
        List<CouponVO> voList = new ArrayList<>();
        for (Coupon coupon : couponList) {
            CouponVO vo = BeanUtils.copyBean(coupon, CouponVO.class);
            //是否可以领取：
            //优惠券还有剩余(issue_num < total_num)
            //且用户已领数量未超过限领数量(统计用户券表user_coupon取出已领数量 < user_limit)
            Long redeemedNum = redeemedMap.getOrDefault(coupon.getId(), 0L);  //用户已领数量
            boolean available = coupon.getIssueNum() < coupon.getTotalNum()
                    && redeemedNum.intValue() < coupon.getUserLimit();
            vo.setAvailable(available);  //是否可以领取
            //是否可以使用：
            //用户是否有已经领取，尚未使用的券
            //如果有，则显示为去使用(统计用户券表user_coupon取出当前用户已领且未使用的券数量)
            Long unusedNum = unusedMap.getOrDefault(coupon.getId(), 0L);
            boolean received = unusedNum > 0;
            vo.setReceived(received);  //是否可以使用
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 将优惠券信息缓存到Redis中
     * 缓存的信息：优惠券id、领取开始时间、领取结束时间、发放总数量、每个人限领的数量，结构：Hash
     * @param coupon 优惠券信息
     */
    private void cacheCouponInfo(Coupon coupon) {
        //1.拼接Redis中缓存优惠券信息的key
        String key = PromotionConstants.COUPON_CACHE_KEY_PREFIX + coupon.getId();  //prs:coupon:优惠券id

        //2.组织数据
        Map<String, String> map = new HashMap<>(4);
        map.put("issueBeginTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueBeginTime())));
        map.put("issueEndTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueEndTime())));
        map.put("totalNum", String.valueOf(coupon.getTotalNum()));
        map.put("userLimit", String.valueOf(coupon.getUserLimit()));

        //3.写缓存
        redisTemplate.opsForHash().putAll(key, map);
    }
}
