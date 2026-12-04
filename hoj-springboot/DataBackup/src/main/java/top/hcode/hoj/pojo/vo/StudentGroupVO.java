package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 学生组回传实体
 */
@Schema(name = "学生组回传实体", description = "")
@Data
public class StudentGroupVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "学生组id")
    private Long id;

    @Schema(description = "组名")
    private String name;

    @Schema(description = "组主uid")
    private String ownerUid;
    private String ownerUsername;

    @Schema(description = "组描述")
    private String description;

    @Schema(description = "成员数量")
    private Integer memberCount;

    private Date gmtCreate;

    private Date gmtModified;
}
