package com.tianji.remark.controller;


import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.service.ILikedRecordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

/**
 * <p>
 * 点赞记录表 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-26
 */
@Api(tags = "点赞相关接口")
@RestController
@RequestMapping("/likes")
@RequiredArgsConstructor
public class LikedRecordController {

    private final ILikedRecordService likedRecordService;

    /**
     * 点赞或取消赞
     * @param dto 点赞记录表单实体
     * 改进：基于redis实现做点赞、取消赞，基于redis统计业务id的总点赞数
     */
    @ApiOperation("点赞或取消赞")
    @PostMapping
    public void addLikeRecord(@RequestBody @Validated LikeRecordFormDTO dto) {
        likedRecordService.addLikeRecord(dto);
    }

    /**
     * 批量查询点赞状态
     * @param bizIds 业务id集合
     * @return 当前用户点了赞的业务id集合
     * 查询当前用户对哪些业务点了赞
     * 改进：基于redis批量查询点赞状态
     * 再优化：redis使用管道(Pipelining)提高查询速度
     */
    @ApiOperation("批量查询点赞状态")
    @GetMapping("/list")
    public Set<Long> getLikesStatusByBizIds(@RequestParam List<Long> bizIds) {  //接收集合类型的参数必须加@RequestParam
        return likedRecordService.getLikesStatusByBizIds(bizIds);
    }
}
