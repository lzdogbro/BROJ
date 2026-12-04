package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2022/3/16 15:24
 * @Description:
 */
@Data
public class ReplyVO {

    private Integer id;

    @Schema(description = "评论id")
    private Integer commentId;

    @Schema(description = "回复评论者id")
    private String fromUid;

    @Schema(description = "回复评论者用户名")
    private String fromName;

    @Schema(description = "回复评论者头像地址")
    private String fromAvatar;

    @Schema(description = "回复评论者性别")
    private String fromGender;

    @Schema(description = "回复评论者角色")
    private String fromRole;

    @Schema(description = "回复评论者头衔名称")
    private String fromTitleName;

    @Schema(description = "回复评论者头衔背景颜色")
    private String fromTitleColor;

    @Schema(description = "被回复的用户id")
    private String toUid;

    @Schema(description = "被回复的用户名")
    private String toName;

    @Schema(description = "被回复的用户头像地址")
    private String toAvatar;

    @Schema(description = "回复的内容")
    private String content;

    @Schema(description = "是否封禁或删除 0正常，1封禁")
    private Integer status;

    private Date gmtCreate;

    private Date gmtModified;
}