package top.hcode.hoj.pojo.entity.discussion;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/5/5 19:03
 * @Description:
 */

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "Reply对象", description="")
public class Reply {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @Schema(description = "评论id")
    private Integer commentId;

    @Schema(description = "回复评论者id")
    private String fromUid;

    @Schema(description = "回复评论者用户名")
    private String fromName;

    @Schema(description = "回复评论者头像地址")
    private String fromAvatar;

    @Schema(description = "回复评论者角色")
    private String fromRole;

    @Schema(description = "被回复的用户id")
    private String toUid;

    @Schema(description = "被回复的用户名")
    private String toName;

    @Schema(description = "被回复的用户头像地址")
    private String toAvatar;

    @Schema(description = "回复的内容")
    private String content;

    @Schema(description = "是否封禁或删除 0正常，1封禁")
    @TableLogic
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;
}