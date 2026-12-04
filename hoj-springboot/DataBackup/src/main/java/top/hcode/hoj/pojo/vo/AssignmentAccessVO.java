package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 作业访问上下文回传实体（阅读接口统一返回，前端据此放权，不得按角色自行推导）
 */
@Data
@Accessors(chain = true)
@Schema(name = "作业访问上下文回传实体", description = "")
public class AssignmentAccessVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "访问模式 STUDENT/PREVIEW")
    private String mode;

    @Schema(description = "是否被下发（存在下发快照）")
    private Boolean assigned;

    @Schema(description = "是否可查看")
    private Boolean canView;

    @Schema(description = "是否可正式提交")
    private Boolean canSubmit;

    @Schema(description = "是否可管理（编辑/发布/延期/删除）")
    private Boolean canManage;

    @Schema(description = "是否可查看学生统计")
    private Boolean canViewStats;

    @Schema(description = "访问原因枚举 ASSIGNED_STUDENT/OWNER_PREVIEW/ROOT_PREVIEW/PROBLEM_ADMIN_PREVIEW")
    private String reason;
}
