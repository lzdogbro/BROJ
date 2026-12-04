package top.hcode.hoj.manager.admin.system;

import cn.hutool.core.map.MapUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.shiro.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import top.hcode.hoj.dao.contest.ContestEntityService;
import top.hcode.hoj.dao.judge.JudgeEntityService;
import top.hcode.hoj.dao.user.SessionEntityService;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.pojo.entity.user.Session;
import top.hcode.hoj.shiro.AccountProfile;

import java.util.List;
import java.util.Map;

/**
 * @Author: Himit_ZH
 * @Date: 2022/3/9 21:44
 * @Description:
 */
@Component
public class DashboardManager {

    @Autowired
    private ContestEntityService contestEntityService;

    @Autowired
    private JudgeEntityService judgeEntityService;

    @Autowired
    private UserInfoEntityService userInfoEntityService;

    @Autowired
    private SessionEntityService sessionEntityService;

    public Session getRecentSession() {
        // 需要获取一下该token对应用户的数据
        AccountProfile userRolesVo = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        String uid = userRolesVo.getUid();
        // 只统计浏览器会话：脚本/健康检查（curl、wget 等）也会写 session 表，
        // 否则仪表盘的 OS/Browser 会被这类请求顶成 Unknown。
        QueryWrapper<Session> wrapper = new QueryWrapper<Session>()
                .eq("uid", uid)
                .like("user_agent", "Mozilla")
                .orderByDesc("gmt_create");
        List<Session> sessionList = sessionEntityService.list(wrapper);
        if (sessionList.isEmpty()) {
            // 完全没有浏览器会话时退回原始口径，至少给出最近一条
            sessionList = sessionEntityService.list(
                    new QueryWrapper<Session>().eq("uid", uid).orderByDesc("gmt_create"));
        }
        if (sessionList.isEmpty()) {
            return new Session();
        }
        // 当前登录通常已写入一条，返回上一条更接近「上次登录」；只有一条时退回它
        return sessionList.size() > 1 ? sessionList.get(1) : sessionList.get(0);
    }

    public Map<Object, Object> getDashboardInfo() {
        long userNum = userInfoEntityService.count();
        int recentContestNum = contestEntityService.getWithinNext14DaysContests().size();
        int todayJudgeNum = judgeEntityService.getTodayJudgeNum();
        return MapUtil.builder()
                .put("userNum", userNum)
                .put("recentContestNum", recentContestNum)
                .put("todayJudgeNum", todayJudgeNum).map();
    }
}