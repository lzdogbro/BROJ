package top.hcode.hoj.manager.assignment;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.shiro.SecurityUtils;
import org.springframework.stereotype.Component;
import top.hcode.hoj.common.exception.StatusForbiddenException;
import top.hcode.hoj.common.exception.StatusNotFoundException;
import top.hcode.hoj.dao.assignment.AssignmentEntityService;
import top.hcode.hoj.dao.assignment.AssignmentStudentEntityService;
import top.hcode.hoj.pojo.entity.assignment.Assignment;
import top.hcode.hoj.pojo.entity.assignment.AssignmentStudent;
import top.hcode.hoj.pojo.vo.AssignmentAccessVO;
import top.hcode.hoj.shiro.AccountProfile;

import jakarta.annotation.Resource;
import java.util.Date;

/**
 * 作业资源级权限求值器（单一来源）
 *
 * <p>能力（canView/canSubmit/canManage/canViewStats）动态计算、不落库；
 * Shiro 角色注解只负责接口粗粒度门禁，资源级授权一律走本服务。</p>
 */
@Component
public class AssignmentAccessService {

    public static final String MODE_STUDENT = "STUDENT";
    public static final String MODE_PREVIEW = "PREVIEW";

    public static final String REASON_ASSIGNED_STUDENT = "ASSIGNED_STUDENT";
    public static final String REASON_OWNER_PREVIEW = "OWNER_PREVIEW";
    public static final String REASON_ROOT_PREVIEW = "ROOT_PREVIEW";
    public static final String REASON_PROBLEM_ADMIN_PREVIEW = "PROBLEM_ADMIN_PREVIEW";

    @Resource
    private AssignmentEntityService assignmentEntityService;

    @Resource
    private AssignmentStudentEntityService assignmentStudentEntityService;

    /**
     * 计算当前用户对某作业的访问上下文（纯计算，不抛异常）。
     */
    public AssignmentAccessVO resolve(Assignment assignment) {
        AccountProfile profile = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        String uid = profile == null ? null : profile.getUid();
        boolean isRoot = SecurityUtils.getSubject().hasRole("root");
        boolean isProblemAdmin = SecurityUtils.getSubject().hasRole("problem_admin");

        boolean isDeleted = assignment.getIsDeleted() != null && assignment.getIsDeleted() == 1;
        boolean isPublished = assignment.getStatus() != null && assignment.getStatus() == 1;
        boolean isOwner = uid != null && uid.equals(assignment.getCreatorUid());
        boolean isAssigned = uid != null && assignmentStudentEntityService.count(
                new QueryWrapper<AssignmentStudent>().eq("aid", assignment.getId()).eq("uid", uid)) > 0;
        boolean isWithinWindow = isWithinWindow(assignment);

        boolean canView;
        if (isDeleted) {
            canView = false;
        } else if (!isPublished) {
            // 草稿仅 root 和创建者可查看
            canView = isRoot || isOwner;
        } else {
            // 已发布：root、创建者、problem_admin 或被下发学生
            canView = isRoot || isOwner || isProblemAdmin || isAssigned;
        }

        boolean canSubmit = isPublished && isAssigned && isWithinWindow;
        boolean canManage = !isDeleted && (isRoot || isOwner);
        boolean canViewStats = !isDeleted && (isRoot || isOwner);

        String mode = isAssigned ? MODE_STUDENT : MODE_PREVIEW;
        String reason;
        if (isAssigned) {
            reason = REASON_ASSIGNED_STUDENT;
        } else if (isOwner) {
            reason = REASON_OWNER_PREVIEW;
        } else if (isRoot) {
            reason = REASON_ROOT_PREVIEW;
        } else if (isProblemAdmin) {
            reason = REASON_PROBLEM_ADMIN_PREVIEW;
        } else {
            reason = null;
        }

        return new AssignmentAccessVO()
                .setMode(mode)
                .setAssigned(isAssigned)
                .setCanView(canView)
                .setCanSubmit(canSubmit)
                .setCanManage(canManage)
                .setCanViewStats(canViewStats)
                .setReason(reason);
    }

    /**
     * 校验查看权限并返回作业实体；已删除按不存在处理。
     */
    public Assignment requireView(Long aid) throws StatusNotFoundException, StatusForbiddenException {
        Assignment assignment = assignmentEntityService.getById(aid);
        if (assignment == null || (assignment.getIsDeleted() != null && assignment.getIsDeleted() == 1)) {
            throw new StatusNotFoundException("该作业不存在！");
        }
        if (!resolve(assignment).getCanView()) {
            throw new StatusForbiddenException("对不起，你无权限查看该作业！");
        }
        return assignment;
    }

    /**
     * 校验正式提交权限：已发布 + 已被下发 + 时间窗内。
     */
    public void requireSubmit(Assignment assignment, String uid) throws StatusForbiddenException {
        if (assignment.getIsDeleted() != null && assignment.getIsDeleted() == 1) {
            throw new StatusForbiddenException("该作业已删除，不可提交！");
        }
        if (assignment.getStatus() == null || assignment.getStatus() != 1) {
            throw new StatusForbiddenException("该作业尚未发布，不可提交！");
        }
        if (assignment.getStartTime() != null && new Date().before(assignment.getStartTime())) {
            throw new StatusForbiddenException("作业未开始，不可提交！");
        }
        if (assignment.getEndTime() != null && new Date().after(assignment.getEndTime())) {
            throw new StatusForbiddenException("作业已结束，不可再提交！");
        }
        long count = assignmentStudentEntityService.count(
                new QueryWrapper<AssignmentStudent>().eq("aid", assignment.getId()).eq("uid", uid));
        if (count == 0) {
            throw new StatusForbiddenException("你未被布置该作业，无权提交！");
        }
    }

    /**
     * 校验管理权限（创建者或 root）。
     */
    public void requireManage(Assignment assignment) throws StatusForbiddenException {
        if (!isOwnerOrRoot(assignment.getCreatorUid())) {
            throw new StatusForbiddenException("对不起，你无权限操作！");
        }
    }

    /**
     * 校验学生统计查看权限（创建者或 root；problem_admin 无此能力）。
     */
    public void requireViewStats(Assignment assignment) throws StatusForbiddenException {
        requireManage(assignment);
    }

    private boolean isOwnerOrRoot(String ownerUid) {
        if (SecurityUtils.getSubject().hasRole("root")) {
            return true;
        }
        AccountProfile profile = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        return profile != null && profile.getUid().equals(ownerUid);
    }

    private boolean isWithinWindow(Assignment assignment) {
        Date now = new Date();
        boolean afterStart = assignment.getStartTime() == null || !now.before(assignment.getStartTime());
        boolean beforeEnd = assignment.getEndTime() == null || !now.after(assignment.getEndTime());
        return afterStart && beforeEnd;
    }
}
