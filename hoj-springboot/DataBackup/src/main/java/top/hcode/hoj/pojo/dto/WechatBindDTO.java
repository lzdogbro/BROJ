package top.hcode.hoj.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 家长绑定孩子请求
 */
@Data
public class WechatBindDTO {

    @Schema(description = "6 位一次性绑定码")
    private String bindCode;

    @Schema(description = "孩子学号")
    private String number;

    @Schema(description = "孩子真实姓名")
    private String realname;
}
