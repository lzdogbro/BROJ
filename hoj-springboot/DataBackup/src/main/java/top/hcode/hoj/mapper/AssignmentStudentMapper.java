package top.hcode.hoj.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;
import top.hcode.hoj.pojo.entity.assignment.AssignmentStudent;
import top.hcode.hoj.pojo.vo.AssignmentCompletionVO;
import top.hcode.hoj.pojo.vo.AssignmentStudentVO;
import top.hcode.hoj.pojo.vo.WechatSubmitVO;

import java.util.List;

/**
 * 作业下发快照 Mapper
 */
@Mapper
@Repository
public interface AssignmentStudentMapper extends BaseMapper<AssignmentStudent> {

    List<AssignmentStudentVO> getAssignmentStudentList(@Param("aid") Long aid);

    int countAcceptedByAidUid(@Param("aid") Long aid, @Param("uid") String uid, @Param("acceptedStatus") int acceptedStatus);

    int countProblemByAid(@Param("aid") Long aid);

    List<Long> getAcceptedPidsByAidUid(@Param("aid") Long aid, @Param("uid") String uid, @Param("acceptedStatus") int acceptedStatus);

    List<WechatSubmitVO> getSubmittedPidsByAidUid(@Param("aid") Long aid, @Param("uid") String uid);

    List<AssignmentCompletionVO> getCompletionMatrix(@Param("aid") Long aid, @Param("acceptedStatus") int acceptedStatus);
}
