package top.hcode.hoj.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 微信登录请求
 */
@Data
public class WechatLoginDTO {

    @Schema(description = "wx.login() 返回的临时 code")
    private String code;

    @Schema(description = "微信昵称，可选")
    private String nickname;

    @Schema(description = "头像 URL，可选")
    private String avatar;
}
