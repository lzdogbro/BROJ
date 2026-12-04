package top.hcode.hoj.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author Himit_ZH
 * @Date 2022/10/3
 */
@Schema(name = "比赛滚榜页面所需提交信息")
@Data
public class ContestScrollBoardSubmissionVO {

    @Schema(description = "用户id")
    private String uid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "真实姓名")
    private String realname;

    @Schema(description = "学校")
    private String school;

    @Schema(description = "头像图片地址")
    private String avatar;

    @Schema(description = "性别")
    private String gender;

    @Schema(description = "提交id")
    private Long submitId;

    @Schema(description = "提交结果状态")
    private Integer status;

    @Schema(description = "提交时间")
    @JsonFormat(pattern = "yyyy/MM/dd HH:mm:ss", timezone = "GMT+8")
    private Date submitTime;

    @Schema(description = "比赛题目id")
    private String displayId;
}
