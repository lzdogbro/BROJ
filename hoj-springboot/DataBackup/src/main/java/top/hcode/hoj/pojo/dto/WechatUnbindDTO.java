package top.hcode.hoj.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 家长解绑孩子请求
 */
@Data
public class WechatUnbindDTO {

    @Schema(description = "要解绑的孩子 uid")
    private String studentUid;
}
