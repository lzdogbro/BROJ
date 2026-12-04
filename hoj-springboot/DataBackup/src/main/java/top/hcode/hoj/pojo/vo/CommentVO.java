package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;
import java.util.List;

/**
 * @Author: Himit_ZH
 * @Date: 2021/5/5 22:30
 * @Description:
 */
@Schema(name = "评论数据列表VO", description = "")
@Data
public class CommentVO {

    @Schema(description = "评论id")
    private Integer id;

    @Schema(description = "评论内容")
    private String content;

    @Schema(description = "评论者id")
    private String fromUid;

    @Schema(description = "评论者用户名")
    private String fromName;

    @Schema(description = "评论组头像地址")
    private String fromAvatar;

    @Schema(description = "评论者性别")
    private String fromGender;

    @Schema(description = "评论者角色")
    private String fromRole;

    @Schema(description = "评论者头衔名称")
    private String fromTitleName;

    @Schema(description = "评论者头衔背景颜色")
    private String fromTitleColor;

    @Schema(description = "点赞数量")
    private Integer likeNum;

    @Schema(description = "该评论的总回复数")
    private Integer totalReplyNum;

    private Date gmtCreate;

    @Schema(description = "该评论回复列表")
    private List<ReplyVO> replyList;
}