package top.hcode.hoj.service.oj;

import com.baomidou.mybatisplus.core.metadata.IPage;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.pojo.vo.AssignmentUnfinishedVO;
import top.hcode.hoj.pojo.vo.AssignmentVO;

import java.util.HashMap;

/**
 * 学生视图作业 Service
 */
public interface AssignmentService {

    CommonResult<IPage<AssignmentVO>> getMyAssignmentList(Integer limit, Integer currentPage);

    CommonResult<HashMap<String, Object>> getAssignmentDetail(Long aid);

    CommonResult<HashMap<String, Object>> getAssignmentProblemList(Long aid);

    CommonResult<HashMap<String, Object>> getAssignmentProblemDetails(Long aid, String problemId);

    CommonResult<AssignmentUnfinishedVO> getUnfinishedCount();
}
