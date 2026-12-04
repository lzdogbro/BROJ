package top.hcode.hoj.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.util.Date;

@Data
public class ProblemPush {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long pid;
    private String operatorUid;
    private String uid;
    private Date deadline;
    private Integer status;
    private Date gmtCreate;
    private Date gmtFinish;
}
