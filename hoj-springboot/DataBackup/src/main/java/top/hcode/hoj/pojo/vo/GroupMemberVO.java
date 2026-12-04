package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: LengYun
 * @Date: 2022/3/11 13:36
 * @Description:
 */
@Schema(name = "GroupMemberVO", description="")
@Data
public class GroupMemberVO {

    @Schema(description = "id")
    private Long id;

    @Schema(description = "团队id")
    private Long gid;

    @Schema(description = "用户id")
    private String uid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "当前状态")
    private Integer auth;

    @Schema(description = "申请理由")
    private String reason;

    @Schema(description = "创建时间")
    private Date gmtCreate;

    @Schema(description = "修改时间")
    private Date gmtModify;
}
