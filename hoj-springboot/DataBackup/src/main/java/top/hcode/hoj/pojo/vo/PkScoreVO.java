package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * @Description: PK积分VO
 */
@Schema(name = "PK积分", description="")
@Data
public class PkScoreVO {

    @Schema(description = "用户ID")
    private String uid;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "头像")
    private String avatar;

    @Schema(description = "PK积分")
    private Integer pkScore;

    private java.math.BigDecimal ladderScore;

    @Schema(description = "总对战场次")
    private Integer totalMatches;

    @Schema(description = "胜场")
    private Integer wins;

    @Schema(description = "负场")
    private Integer losses;

    @Schema(description = "平局")
    private Integer draws;
}
