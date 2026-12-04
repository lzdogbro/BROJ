package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;

/**
 * @Description: PK对战详情VO
 */
@Schema(name = "PK对战详情", description="")
@Data
public class PkMatchVO {

    public Date getExpiresAt() {
        return gmtCreate == null ? null : new Date(gmtCreate.getTime() + 60_000);
    }

    @Schema(description = "对战ID")
    private Long id;

    private java.math.BigDecimal initiatorLadderScore;
    private java.math.BigDecimal opponentLadderScore;
    private top.hcode.hoj.manager.rating.LadderReplay.Entry initiatorLadder;
    private top.hcode.hoj.manager.rating.LadderReplay.Entry opponentLadder;

    @Schema(description = "题目ID（内部）")
    private Long problemId;

    @Schema(description = "题目展示ID")
    private String problemDisplayId;

    @Schema(description = "题目名称")
    private String problemTitle;

    @Schema(description = "发起者用户ID")
    private String initiatorUid;

    @Schema(description = "发起者用户名")
    private String initiatorUsername;

    @Schema(description = "发起者昵称")
    private String initiatorNickname;

    @Schema(description = "发起者头像")
    private String initiatorAvatar;

    @Schema(description = "发起者性别")
    private String initiatorGender;

    @Schema(description = "发起者PK积分")
    private Integer initiatorPkScore;

    @Schema(description = "对手用户ID")
    private String opponentUid;

    @Schema(description = "对手用户名")
    private String opponentUsername;

    @Schema(description = "对手昵称")
    private String opponentNickname;

    @Schema(description = "对手头像")
    private String opponentAvatar;

    @Schema(description = "对手性别")
    private String opponentGender;

    @Schema(description = "对手PK积分")
    private Integer opponentPkScore;

    @Schema(description = "对战状态: 0=等待接受, 1=进行中, 2=发起者胜, 3=对手胜, 4=平局, 5=已拒绝, 6=已取消")
    private Integer status;

    @Schema(description = "胜者用户ID")
    private String winnerUid;

    @Schema(description = "胜者用户名")
    private String winnerUsername;

    @Schema(description = "发起者AC的提交ID")
    private Long initiatorSubmitId;

    @Schema(description = "对手AC的提交ID")
    private Long opponentSubmitId;

    @Schema(description = "对战开始时间")
    private Date startTime;

    @Schema(description = "对战结束时间")
    private Date endTime;

    @Schema(description = "投降者用户ID")
    private String surrenderUid;

    @Schema(description = "剩余秒数（进行中时计算）")
    private Long remainingSeconds;

    @Schema(description = "发起者分数变化")
    private Integer initiatorScoreChange;

    @Schema(description = "对手分数变化")
    private Integer opponentScoreChange;

    @Schema(description = "创建时间")
    private Date gmtCreate;
}
