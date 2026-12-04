package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 作业题目完成矩阵单元格（题目 × 学生 的完成/提交情况）
 */
@Schema(name = "作业题目完成矩阵单元格", description = "")
@Data
public class AssignmentCompletionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "题目id(内部pid)")
    private Long pid;

    @Schema(description = "学生uid")
    private String uid;

    @Schema(description = "该题是否已AC 1是 0否")
    private Integer accepted;

    @Schema(description = "该题提交次数")
    private Integer submitCount;

    @Schema(description = "最近一次提交id")
    private Long lastSubmitId;

    @Schema(description = "最近一次提交时间")
    private Date lastSubmitTime;
}
