package top.hcode.hoj.pojo.entity.chat;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * @Description: 私聊消息实体
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "PrivateChat", description="")
public class PrivateChat {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "发送者用户id")
    private String senderId;

    @Schema(description = "接收者用户id")
    private String recipientId;

    @Schema(description = "消息内容")
    private String content;

    @Schema(description = "是否已读，0未读，1已读")
    private Boolean state;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;
}
