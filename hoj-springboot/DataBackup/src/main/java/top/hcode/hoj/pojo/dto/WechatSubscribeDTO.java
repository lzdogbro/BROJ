package top.hcode.hoj.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅消息授权上报请求
 */
@Data
public class WechatSubscribeDTO {

    @Schema(description = "微信订阅消息模板 id")
    private String templateId;

    @Schema(description = "事件类型：assignment_publish / assignment_done")
    private String eventType;
}
