package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 作业题目列表回传实体（学生视图）
 */
@Schema(name = "作业题目列表回传实体", description = "")
@Data
public class AssignmentProblemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "作业内展示编号 A/B/C")
    private String displayId;

    @Schema(description = "题目id(problem.id)")
    private Long pid;

    @Schema(description = "题目展示id(problem.problem_id)")
    private String problemId;

    @Schema(description = "题目标题")
    private String title;

    @Schema(description = "题目难度")
    private Integer difficulty;

    @Schema(description = "题目类型")
    private Integer type;

    @Schema(description = "分值(预留,AC制暂用)")
    private Integer score;

    @Schema(description = "题目权限 0公开 1私有 2隐藏")
    private Integer auth;

    @Schema(description = "学生此题状态 0未AC 1已AC")
    private Integer status;
}
