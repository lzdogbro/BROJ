package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Description: 私聊消息VO
 */
@Schema(name = "私聊消息", description="")
@Data
public class PrivateChatVO {

    @Schema(description = "消息id")
    private Long id;

    @Schema(description = "发送者id")
    private String senderId;

    @Schema(description = "发送者用户名")
    private String senderUsername;

    @Schema(description = "发送者头像")
    private String senderAvatar;

    @Schema(description = "发送者性别")
    private String senderGender;

    @Schema(description = "发送者昵称")
    private String senderNickname;

    @Schema(description = "消息内容")
    private String content;

    @Schema(description = "是否已读")
    private Boolean state;

    @Schema(description = "发送时间")
    private Date gmtCreate;
}
