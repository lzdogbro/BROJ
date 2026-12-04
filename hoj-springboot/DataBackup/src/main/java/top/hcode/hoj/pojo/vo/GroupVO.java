package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: LengYun
 * @Date: 2022/3/11 13:36
 * @Description:
 */

@Schema(name = "团队查询对象GroupVo", description="")
@Data
public class GroupVO {
    @Schema(description = "团队id")
    private Long id;

    @Schema(description = "头像地址")
    private String avatar;

    @Schema(description = "团队拥有者的用户名")
    private String owner;

    @Schema(description = "团队名称")
    private String name;

    @Schema(description = "团队简称")
    private String shortName;

    @Schema(description = "团队简介")
    private String brief;

    @Schema(description = "团队介绍")
    private String description;

    @Schema(description = "0为直接加入，1为输入密码加入，2为申请加入")
    private Integer auth;

    @Schema(description = "是否隐藏")
    private Boolean visible;

    @Schema(description = "该团队的总人数")
    private Integer memberCount;

    @Schema(description = "团队创建时间")
    private Date gmtCreate;
}
