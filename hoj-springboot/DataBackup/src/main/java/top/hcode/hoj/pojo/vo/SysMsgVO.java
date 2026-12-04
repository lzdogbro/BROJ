package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/10/3 16:36
 * @Description:
 */
@Schema(name = "用户的系统消息", description="")
@Data
public class SysMsgVO {

    private Long id;

    @Schema(description = "通知标题")
    private String title;

    @Schema(description = "通知内容")
    private String content;

    @Schema(description = "发布通知的管理员id")
    private String adminId;

    @Schema(description = "消息类型，系统通知Sys、我的信息Mine")
    private String type;

    @Schema(description = "是否已读")
    private Boolean state;

    private Date gmtCreate;


}