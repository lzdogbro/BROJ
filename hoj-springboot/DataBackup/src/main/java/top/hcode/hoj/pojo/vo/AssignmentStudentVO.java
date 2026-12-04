package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 管理详情：作业下发学生完成统计回传实体
 */
@Schema(name = "作业下发学生完成统计回传实体", description = "")
@Data
public class AssignmentStudentVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "学生uid")
    private String uid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "真实姓名")
    private String realname;

    @Schema(description = "已AC题数")
    private Integer acceptedCount;

    @Schema(description = "0未完成 1已完成")
    private Integer status;

    @Schema(description = "得分(预留)")
    private Integer score;

    @Schema(description = "完成时间")
    private Date gmtFinish;
}
