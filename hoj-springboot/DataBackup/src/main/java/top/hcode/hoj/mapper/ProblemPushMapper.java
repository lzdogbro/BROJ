package top.hcode.hoj.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Update;
import top.hcode.hoj.pojo.entity.ProblemPush;
import java.util.List;

@Mapper
public interface ProblemPushMapper extends BaseMapper<ProblemPush> {
    @Select("select distinct u.uuid uid, u.username, case when p.id is null then 0 else 1 end pushed from user_info u left join problem_push p on p.uid=u.uuid and p.pid=#{pid} and p.status=0 where u.status=0 and u.username like concat('%',#{keyword},'%') limit 50")
    List<java.util.Map<String,Object>> findUsers(@Param("pid") Long pid, @Param("keyword") String keyword);
    @Select("select p.id, p.pid, p.deadline, pr.problem_id problemId, pr.title from problem_push p join problem pr on pr.id=p.pid where p.uid=#{uid} and p.status=0 and (p.deadline is null or p.deadline >= now()) order by p.deadline asc limit 20")
    List<java.util.Map<String,Object>> findMyTodos(@Param("uid") String uid);

    @Insert("insert into problem_push(pid,operator_uid,uid,deadline,status,gmt_create,gmt_finish) " +
            "select #{pid},#{operatorUid},#{uid},#{deadline}," +
            "if(exists(select 1 from user_acproblem where pid=#{pid} and uid=#{uid}),1,0),now()," +
            "if(exists(select 1 from user_acproblem where pid=#{pid} and uid=#{uid}),now(),null) " +
            "on duplicate key update operator_uid=values(operator_uid),deadline=values(deadline)," +
            "status=values(status),gmt_create=now(),gmt_finish=values(gmt_finish)")
    int upsertPending(@Param("pid") Long pid, @Param("operatorUid") String operatorUid,
                      @Param("uid") String uid, @Param("deadline") java.util.Date deadline);

    @Update("update problem_push set status=1,gmt_finish=now() where pid=#{pid} and uid=#{uid} and status=0")
    int completePending(@Param("pid") Long pid, @Param("uid") String uid);
}
