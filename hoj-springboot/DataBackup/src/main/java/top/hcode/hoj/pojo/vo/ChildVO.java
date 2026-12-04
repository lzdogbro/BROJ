package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * 孩子信息（家长视角）
 */
@Data
public class ChildVO {

    @Schema(description = "孩子平台 uid")
    private String studentUid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "真实姓名")
    private String realname;

    @Schema(description = "学号")
    private String number;

    @Schema(description = "学校")
    private String school;

    @Schema(description = "绑定时间")
    private Date boundAt;
}
