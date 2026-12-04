package top.hcode.hoj.pojo.vo;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/5/7 10:06
 * @Description:
 */
@Data
@Schema(name = "讨论数据VO", description = "")
public class DiscussionVO {

    private Integer id;

    @Schema(description = "分类id")
    private Integer categoryId;

    @Schema(description = "分类名字")
    private String categoryName;

    @Schema(description = "讨论标题")
    private String title;

    @Schema(description = "讨论简介")
    private String description;

    @Schema(description = "讨论内容")
    private String content;

    @Schema(description = "题目关联 默认为null则不关联题目")
    private String pid;

    @Schema(description = "发表者id")
    private String uid;

    @Schema(description = "发表者用户名")
    private String author;

    @Schema(description = "发表者头像地址")
    private String avatar;

    @Schema(description = "发表者性别")
    private String gender;

    @Schema(description = "发表者头衔名称")
    private String titleName;

    @Schema(description = "发表者头衔背景颜色")
    private String titleColor;

    @Schema(description = "发表者角色")
    private String role;

    @Schema(description = "浏览数量")
    private Integer viewNum;

    @Schema(description = "点赞数量")
    private Integer likeNum;

    @Schema(description = "如果有登录的话，是否点赞了")
    private Boolean hasLike;

    @Schema(description = "优先级，是否置顶")
    private Boolean topPriority;

    @Schema(description = "团队ID")
    private Long gid;

    @Schema(description = "是否封禁 0正常，1封禁")
    @TableLogic
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;
}