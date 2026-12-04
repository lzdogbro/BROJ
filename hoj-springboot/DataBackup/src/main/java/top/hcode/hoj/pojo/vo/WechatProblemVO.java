package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * 家长侧作业题目状态
 */
@Data
public class WechatProblemVO {

    @Schema(description = "题目 id")
    private Long pid;

    @Schema(description = "作业内展示编号 A/B/C")
    private String displayId;

    @Schema(description = "题目标题")
    private String title;

    @Schema(description = "状态：AC / 已提交未AC / 未做")
    private String status;

    @Schema(description = "分值")
    private Integer score;

    @Schema(description = "最近提交时间")
    private Date submitTime;
}
