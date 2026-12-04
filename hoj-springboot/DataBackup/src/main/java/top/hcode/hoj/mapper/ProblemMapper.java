package top.hcode.hoj.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.springframework.stereotype.Repository;
import top.hcode.hoj.pojo.vo.ProblemVO;
import top.hcode.hoj.pojo.entity.problem.Problem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;
import java.util.Map;

/**
 * <p>
 * Mapper 接口
 * </p>
 *
 * @author Himit_ZH
 * @since 2020-10-23
 */
@Mapper
@Repository
public interface ProblemMapper extends BaseMapper<Problem> {
    List<ProblemVO> getProblemList(IPage page,
                                   @Param("pid") Long pid,
                                   @Param("keyword") String keyword,
                                   @Param("difficulty") Integer difficulty,
                                   @Param("source") String source,
                                   @Param("tid") List<Long> tid,
                                   @Param("tagListSize") Integer tagListSize,
                                   @Param("oj") String oj,
                                   @Param("sort") String sort);

    /**
     * 按标签统计公开题目数，口径与 getProblemList 保持一致：
     * p.auth = 1、p.is_group = false；oj = ME 只算本地题，其他 OJ 只算对应的远程题，ALL 不做限制。
     *
     * @param oj 已转大写的 oj 标识（ME / ALL / CF / HDU ...）
     * @return 每行 { tid, cnt }，没有题目的标签不会出现在结果里
     */
    @Select("<script>" +
            "SELECT pt.tid AS tid, COUNT(DISTINCT p.id) AS cnt " +
            "FROM problem p JOIN problem_tag pt ON pt.pid = p.id " +
            "WHERE p.auth = 1 AND p.is_group = false " +
            "<if test=\"oj != null and oj != '' and oj != 'ALL'\">" +
            "<choose>" +
            "<when test=\"oj == 'ME'\">AND p.is_remote = false </when>" +
            "<otherwise>AND p.is_remote = true AND p.problem_id LIKE CONCAT(#{oj}, '%') </otherwise>" +
            "</choose>" +
            "</if>" +
            "GROUP BY pt.tid" +
            "</script>")
    List<Map<String, Object>> countProblemsByTag(@Param("oj") String oj);
}
