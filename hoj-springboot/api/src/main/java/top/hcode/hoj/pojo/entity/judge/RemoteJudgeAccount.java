package top.hcode.hoj.pojo.entity.judge;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * @Author: Himit_ZH
 * @Date: 2021/5/18 17:41
 * @Description:
 */

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "RemoteJudgeAccount对象", description = "远程判题服务的账号")
public class RemoteJudgeAccount {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @Schema(description = "远程oj名字")
    private String oj;

    @Schema(description = "账号用户名")
    private String username;

    @Schema(description = "账号密码")
    private String password;

    @Schema(description = "是否可用")
    private Boolean status;

    @Schema(description = "废弃")
    private Long version;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;

}