package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/10/4 14:03
 * @Description:
 */
@Data
@Schema(name = "系统通知消息", description="")
public class AdminSysNoticeVO {

    private Long id;

    @Schema(description = "通知标题")
    private String title;

    @Schema(description = "通知内容")
    private String content;

    @Schema(description = "发给哪些用户类型,例如全部用户All，指定单个用户Single，管理员Admin")
    private String type;

    @Schema(description = "是否已被拉取过，如果已经拉取过，就无需再次拉取")
    private Boolean state;

    @Schema(description = "发布通知的管理员用户名")
    private String adminUsername;

    private Date gmtCreate;

    private Date gmtModified;
}