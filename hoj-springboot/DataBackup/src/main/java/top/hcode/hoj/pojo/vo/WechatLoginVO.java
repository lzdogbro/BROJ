package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 微信登录返回
 */
@Data
public class WechatLoginVO {

    @Schema(description = "微信 JWT")
    private String token;

    @Schema(description = "当前 openid")
    private String openid;

    @Schema(description = "是否已绑定孩子")
    private Boolean hasChild;
}
