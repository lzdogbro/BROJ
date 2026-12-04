package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * @Author Himit_ZH
 * @Date 2022/10/19
 */
@Data
@Builder
public class UserHomeProblemVO {

    @Schema(description = "主键id")
    private Long id;

    @Schema(description = "题目的自定义ID 例如（HOJ-1000）")
    private String problemId;

    @Schema(description = "题目难度")
    private Integer difficulty;
}
