package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * @Description: 私聊联系人VO
 */
@Schema(name = "私聊联系人", description="")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChatContactVO {

    @Schema(description = "联系人用户id")
    private String uid;

    @Schema(description = "联系人用户名")
    private String username;

    @Schema(description = "联系人头像")
    private String avatar;

    @Schema(description = "联系人性别")
    private String gender;

    @Schema(description = "联系人昵称")
    private String nickname;

    @Schema(description = "最后一条消息内容")
    private String lastContent;

    @Schema(description = "最后一条消息时间")
    private Date lastTime;

    @Schema(description = "未读消息数")
    private Integer unreadCount;
}
