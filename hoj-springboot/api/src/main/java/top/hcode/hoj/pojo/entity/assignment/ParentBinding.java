package top.hcode.hoj.pojo.entity.assignment;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * 家长-孩子绑定实体
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "ParentBinding对象", description = "家长-孩子绑定实体")
public class ParentBinding implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "主键id")
    private Long id;

    @Schema(description = "家长openid")
    private String parentOpenid;

    @Schema(description = "孩子平台uid")
    private String studentUid;

    @Schema(description = "一次性绑定码")
    private String bindCode;

    @Schema(description = "0待确认 1已绑定 2已解绑 3已失效")
    private Integer status;

    @Schema(description = "绑定码过期时间")
    private Date gmtExpire;

    @Schema(description = "校验失败次数")
    private Integer attemptCount;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;

}
