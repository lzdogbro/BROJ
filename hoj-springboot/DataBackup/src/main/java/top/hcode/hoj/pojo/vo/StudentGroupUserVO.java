package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 学生组成员回传实体
 */
@Schema(name = "学生组成员回传实体", description = "")
@Data
public class StudentGroupUserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "学生uid")
    private String uid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "真实姓名")
    private String realname;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "学号")
    private String number;

    @Schema(description = "加入时间")
    private Date gmtCreate;
}
