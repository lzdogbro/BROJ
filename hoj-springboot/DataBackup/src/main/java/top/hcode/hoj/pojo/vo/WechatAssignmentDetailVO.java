package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;
import java.util.List;

/**
 * 家长侧作业详情（含题目明细）
 */
@Data
public class WechatAssignmentDetailVO {

    @Schema(description = "作业 id")
    private Long id;

    @Schema(description = "作业标题")
    private String title;

    @Schema(description = "作业说明")
    private String description;

    @Schema(description = "是否必做 1必做 0选做")
    private Integer isRequired;

    @Schema(description = "开始时间")
    private Date startTime;

    @Schema(description = "截止时间")
    private Date endTime;

    @Schema(description = "题目总数")
    private Integer problemCount;

    @Schema(description = "孩子已 AC 题数")
    private Integer acceptedCount;

    @Schema(description = "是否完成")
    private Boolean completed;

    @Schema(description = "是否进行中")
    private Boolean isRunning;

    @Schema(description = "是否已结束")
    private Boolean isEnded;

    @Schema(description = "题目明细")
    private List<WechatProblemVO> problems;
}
