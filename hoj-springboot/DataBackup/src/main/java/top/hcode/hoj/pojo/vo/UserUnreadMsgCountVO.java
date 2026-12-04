package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @Author: Himit_ZH
 * @Date: 2021/10/1 20:59
 * @Description:
 */
@Schema(name = "用户未读消息统计", description="")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserUnreadMsgCountVO {

    @Schema(description = "未读评论")
    private Integer comment;

    @Schema(description = "未读回复")
    private Integer reply;

    @Schema(description = "未读点赞")
    private Integer like;

    @Schema(description = "未读系统通知")
    private Integer sys;

    @Schema(description = "未读我的消息")
    private Integer mine;

    @Schema(description = "未读私聊消息")
    private Integer chat;
}