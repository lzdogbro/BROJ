package top.hcode.hoj.pojo.entity.pk;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * @Description: PK对战实体
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "PkMatch", description="")
public class PkMatch {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "题目ID")
    private Long problemId;

    @Schema(description = "发起者用户ID")
    private String initiatorUid;

    @Schema(description = "对手用户ID")
    private String opponentUid;

    @Schema(description = "对战状态: 0=等待接受, 1=进行中, 2=发起者胜, 3=对手胜, 4=平局, 5=已拒绝, 6=已取消")
    private Integer status;

    @Schema(description = "胜者用户ID")
    private String winnerUid;

    @Schema(description = "发起者AC的提交ID")
    private Long initiatorSubmitId;

    @Schema(description = "对手AC的提交ID")
    private Long opponentSubmitId;

    @Schema(description = "对战开始时间")
    private Date startTime;

    @Schema(description = "对战结束时间")
    private Date endTime;

    @Schema(description = "投降者用户ID")
    private String surrenderUid;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;
}
