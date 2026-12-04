package top.hcode.hoj.pojo.entity.contest;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * <p>
 *
 * </p>
 *
 * @author Himit_ZH
 * @since 2020-10-23
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@Schema(name = "Contest对象", description = "")
public class Contest implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "比赛id")
    private Long id;

    @Schema(description = "比赛创建者id")
    private String uid;

    @Schema(description = "比赛创建者的用户名")
    private String author;

    @Schema(description = "比赛标题")
    private String title;

    @Schema(description = "0为acm赛制，1为比分赛制")
    private Integer type;

    @Schema(description = "比赛说明")
    private String description;

    @Schema(description = "比赛来源，原创为0，克隆赛为比赛id")
    private Integer source;

    @Schema(description = "0为公开赛，1为私有赛（访问有密码），2为保护赛（提交有密码）")
    private Integer auth;

    @Schema(description = "比赛密码")
    private String pwd;

    @Schema(description = "开始时间")
    private Date startTime;

    @Schema(description = "结束时间")
    private Date endTime;

    @Schema(description = "比赛时长（s）")
    private Long duration;

    @Schema(description = "是否开启封榜")
    private Boolean sealRank;

    @Schema(description = "封榜起始时间，一直到比赛结束，不刷新榜单")
    private Date sealRankTime;

    @Schema(description = "比赛结束是否自动解除封榜,自动转换成真实榜单")
    private Boolean autoRealRank;

    @Schema(description = "-1为未开始，0为进行中，1为已结束")
    private Integer status;

    @Schema(description = "是否可见")
    private Boolean visible;

    @Schema(description = "是否打开打印功能")
    private Boolean openPrint;

    @Schema(description = "是否打开账号限制")
    private Boolean openAccountLimit;

    @Schema(description = "账号限制规则 <prefix>**</prefix><suffix>**</suffix><start>**</start><end>**</end><extra>**</extra>")
    private String accountLimitRule;

    @Schema(description = "排行榜显示（username、nickname、realname）")
    private String rankShowName;

    @Schema(description = "打星用户列表 {\"star_account\":['a','b']}")
    private String starAccount;

    @Schema(description = "是否开放比赛榜单")
    private Boolean openRank;

    @Schema(description = "oi排行榜得分方式，Recent、Highest（最近一次提交、最高得分提交）")
    private String oiRankScoreType;

    @Schema(description = "是否为团队内比赛")
    private Boolean isGroup;

    @Schema(description = "团队ID")
    private Long gid;

    @Schema(description = "奖项类型：0(不设置),1(设置占比),2(设置人数)")
    private Integer awardType;

    @Schema(description = "奖项配置 json")
    private String awardConfig;

    @Schema(description = "是否允许比赛结束后继续交题")
    private Boolean allowEndSubmit;

    @TableField(fill = FieldFill.INSERT)
    private Date gmtCreate;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date gmtModified;


}
