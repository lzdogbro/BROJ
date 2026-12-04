package top.hcode.hoj.pojo.entity.discussion;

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
@Schema(name = "Comment对象", description="")
public class Comment implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @Schema(description = "NULL表示无引用比赛")
    private Long cid;

    @Schema(description = "NULL表示无引用讨论")
    private Integer did;

    @Schema(description = "评论内容")
    private String content;

    @Schema(description = "评论者id")
    private String fromUid;

    @Schema(description = "评论者用户名")
    private String fromName;

    @Schema(description = "评论组头像地址")
    private String fromAvatar;

    @Schema(description = "评论者角色")
    private String fromRole;

    @Schema(description = "点赞数量")
    private Integer likeNum;

    @Schema(description = "是否封禁或删除 0正常，1封禁")
    @TableLogic
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;


}
