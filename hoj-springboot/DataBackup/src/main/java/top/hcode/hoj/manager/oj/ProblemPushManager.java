package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.dao.problem.ProblemEntityService;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.mapper.ProblemPushMapper;
import top.hcode.hoj.pojo.entity.problem.Problem;
import top.hcode.hoj.pojo.entity.user.UserInfo;

import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;

@Component
public class ProblemPushManager {
    private final ProblemPushMapper mapper;
    private final ProblemEntityService problems;
    private final UserInfoEntityService users;

    public ProblemPushManager(ProblemPushMapper mapper, ProblemEntityService problems,
                              UserInfoEntityService users) {
        this.mapper = mapper;
        this.problems = problems;
        this.users = users;
    }

    @Transactional(rollbackFor = Exception.class)
    public void push(Long pid, List<String> requestedUids, Date deadline, String operatorUid)
            throws StatusFailException {
        if (pid == null || problems.count(new QueryWrapper<Problem>().eq("id", pid)) != 1) {
            throw new StatusFailException("题目不存在");
        }
        if (deadline == null || !deadline.after(new Date())) {
            throw new StatusFailException("截止时间必须晚于当前时间");
        }
        LinkedHashSet<String> uids = new LinkedHashSet<>(requestedUids == null ? List.of() : requestedUids);
        uids.removeIf(uid -> uid == null || uid.isBlank());
        if (uids.isEmpty() || uids.size() > 500) {
            throw new StatusFailException("请选择 1～500 名用户");
        }
        long validUsers = users.count(new QueryWrapper<UserInfo>().in("uuid", uids).eq("status", 0));
        if (validUsers != uids.size()) {
            throw new StatusFailException("用户列表包含不存在或已禁用的账号");
        }
        for (String uid : uids) mapper.upsertPending(pid, operatorUid, uid, deadline);
    }
}
