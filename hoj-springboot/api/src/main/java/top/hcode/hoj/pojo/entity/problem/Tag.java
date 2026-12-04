package top.hcode.hoj.pojo.entity.problem;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * <p>
 * 
 * </p>
 *
 * @author Himit_ZH
 * @since 2020-10-23
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "Tag对象", description="")
public class Tag implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "标签名字")
    private String name;

    @Schema(description = "标签颜色")
    private String color;

    @Schema(description = "标签所属oj")
    private String oj;

    @Schema(description = "团队ID")
    private Long gid;

    @Schema(description = "标签分类ID")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long tcid;

    /** 该标签下的公开题目数（非数据库字段，由标签列表接口按当前 oj 统计后回填，供前端置灰空标签） */
    @Schema(description = "该标签下的公开题目数，仅用于展示")
    @TableField(exist = false)
    private Integer problemCount;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;


}
