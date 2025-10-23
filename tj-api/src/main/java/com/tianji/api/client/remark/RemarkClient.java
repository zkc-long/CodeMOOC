package com.tianji.api.client.remark;

import com.tianji.api.client.remark.fallback.RemarkClientFallback;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Set;

@FeignClient(value = "remark-service",
        fallbackFactory = RemarkClientFallback.class)  //被调用方的服务名和指定降级工厂
public interface RemarkClient {

    /**
     * 批量查询点赞状态
     * @param bizIds 业务id集合
     * @return 当前用户点了赞的业务id集合
     * 查询当前用户对哪些业务点了赞
     * 改进：基于redis批量查询点赞状态
     * 再优化：redis使用管道(Pipelining)提高查询速度
     */
    @GetMapping("/likes/list")
    Set<Long> getLikesStatusByBizIds(@RequestParam Iterable<Long> bizIds);
}
