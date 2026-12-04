package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * @Author: Himit_ZH
 * @Date: 2022/3/10 17:51
 * @Description:
 */
@Data
public class AccessVO {

    @Schema(description = "是否有进入比赛或训练的权限")
    private Boolean access;
}