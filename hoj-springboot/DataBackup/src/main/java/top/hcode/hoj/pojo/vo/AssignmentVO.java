package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 作业列表项与详情回传实体
 */
@Schema(name = "作业列表项与详情回传实体", description = "")
@Data
public class AssignmentVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "作业id")
    private Long id;

    @Schema(description = "作业标题")
    private String title;

    @Schema(description = "作业说明")
    private String description;

    @Schema(description = "创建者uid")
    private String creatorUid;

    @Schema(description = "创建者用户名")
    private String creatorUsername;

    @Schema(description = "是否必做 1必做 0选做")
    private Integer isRequired;

    @Schema(description = "0草稿 1已发布")
    private Integer status;

    @Schema(description = "开始时间")
    private Date startTime;

    @Schema(description = "截止时间")
    private Date endTime;

    @Schema(description = "软删除 0正常 1已删除")
    private Integer isDeleted;

    @Schema(description = "题目总数")
    private Integer problemCount;

    @Schema(description = "我的已AC题数(学生视图)")
    private Integer acceptedCount;

    @Schema(description = "是否已完成(学生视图)")
    private Boolean completed;

    @Schema(description = "是否进行中")
    private Boolean isRunning;

    @Schema(description = "是否已结束")
    private Boolean isEnded;

    private Date gmtCreate;

    private Date gmtModified;
}
