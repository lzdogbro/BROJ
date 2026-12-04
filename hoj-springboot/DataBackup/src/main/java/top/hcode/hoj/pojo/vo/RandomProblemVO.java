package top.hcode.hoj.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * @Author: Himit_ZH
 * @Date: 2022/3/11 10:55
 * @Description:
 */
@Data
public class RandomProblemVO {

    @Schema(description = "题目id")
    private String problemId;
}