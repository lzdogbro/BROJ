package top.hcode.hoj.pojo.entity.discussion;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/5/4 22:11
 * @Description:
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "Discussion对象", description="")
public class Discussion {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @Schema(description = "分类id")
    private Integer categoryId;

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

    @Schema(description = "发表者性别（非表字段，查询时填充）")
    @TableField(exist = false)
    private String gender;

    @Schema(description = "发表者角色")
    private String role;

    @Schema(description = "浏览数量")
    private Integer viewNum;

    @Schema(description = "点赞数量")
    private Integer likeNum;

    @Schema(description = "评论数量,包括其评论及其回复数")
    private Integer commentNum;

    @Schema(description = "优先级，是否置顶")
    private Boolean topPriority;

    @Schema(description = "是否封禁或删除 0正常，1封禁")
    private Integer status;

    @Schema(description = "团队ID")
    private Long gid;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;
}