package top.hcode.hoj.pojo.entity.group;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * @Author: LengYun
 * @Date: 2022/3/11 13:36
 * @Description:
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "Group对象", description = "")
@TableName("`group`")
public class Group implements Serializable  {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "团队id")
    private Long id;

    @Schema(description = "头像地址")
    private String avatar;

    @Schema(description = "团队名称")
    private String name;

    @Schema(description = "团队简称")
    private String shortName;

    @Schema(description = "团队简介")
    private String brief;

    @Schema(description = "团队介绍")
    private String description;

    @Schema(description = "团队拥有者的用户名")
    private String owner;

    @Schema(description = "团队拥有者的uuid")
    private String uid;

    @Schema(description = "1为公开团队，2为保护团队，3为私有团队")
    private Integer auth;

    @Schema(description = "团队是否可见")
    private Boolean visible;

    @Schema(description = "是否封禁或删除 0正常，1无效")
    private Integer status;

    @Schema(description = "团队邀请码")
    private String code;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;
}
