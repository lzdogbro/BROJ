package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.shiro.SecurityUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import top.hcode.hoj.manager.presence.PresenceManager;
import org.springframework.util.StringUtils;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.dao.judge.JudgeEntityService;
import top.hcode.hoj.dao.pk.PkMatchEntityService;
import top.hcode.hoj.dao.problem.ProblemEntityService;
import top.hcode.hoj.pojo.entity.problem.Problem;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.dao.user.UserRecordEntityService;
import top.hcode.hoj.pojo.entity.judge.Judge;
import top.hcode.hoj.pojo.entity.pk.PkMatch;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.pojo.vo.PkMatchVO;
import top.hcode.hoj.pojo.vo.PkScoreVO;
import top.hcode.hoj.shiro.AccountProfile;
import top.hcode.hoj.utils.Constants;

import jakarta.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @Description: PK对战业务管理
 */
@Component
public class PkManager {

    @Resource
    private PresenceManager presenceManager;

    @Resource
    private PkLobbyManager lobbyManager;

    @Resource
    private org.mybatis.spring.SqlSessionTemplate sqlSessionTemplate;

    @Resource
    private PkMatchEntityService pkMatchEntityService;

    @Resource
    private UserRecordEntityService userRecordEntityService;

    @Resource
    private JudgeEntityService judgeEntityService;

    @Resource
    private ProblemEntityService problemEntityService;

    @Resource
    private UserInfoEntityService userInfoEntityService;

    /**
     * 获取当前登录用户
     */
    private AccountProfile getCurrentUser() {
        return (AccountProfile) SecurityUtils.getSubject().getPrincipal();
    }

    /**
     * 发起PK邀请
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public Long createPkInvite(String problemId, String opponentUid) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();

        if (opponentUid == null || opponentUid.equals(currentUser.getUid())) {
            throw new StatusFailException("不能与自己进行PK对战");
        }

        presenceManager.lockUsers(currentUser.getUid(), opponentUid);
        presenceManager.requireAvailable(currentUser.getUid(), opponentUid);

        problemId = lobbyManager.chooseProblem(problemId, currentUser.getUid(), opponentUid);

        // 校验题目存在（按problem_id展示ID查询）
        QueryWrapper<Problem> problemQueryWrapper = new QueryWrapper<>();
        problemQueryWrapper.eq("problem_id", problemId).eq("auth", 1).isNull("gid");
        Problem problem = problemEntityService.getOne(problemQueryWrapper);
        if (problem == null) {
            throw new StatusFailException("题目不存在");
        }

        // 校验当前用户没有进行中的PK对战（pending邀请不阻塞，允许同时向多人发邀请）
        List<PkMatchVO> myActive = pkMatchEntityService.getActivePkMatchByUserId(currentUser.getUid());
        if (myActive != null && !myActive.isEmpty()) {
            throw new StatusFailException("你已有一场进行中的PK对战，请先结束");
        }

        // 校验对手没有进行中的PK对战
        List<PkMatchVO> opponentActive = pkMatchEntityService.getActivePkMatchByUserId(opponentUid);
        if (opponentActive != null && !opponentActive.isEmpty()) {
            throw new StatusFailException("对手已有一场进行中的PK对战");
        }

        // 校验对手存在
        UserInfo opponent = userInfoEntityService.getById(opponentUid);
        if (opponent == null) {
            throw new StatusFailException("对手用户不存在");
        }

        // 防重复：检查是否已有同一发起者对同一对手的待接受邀请
        QueryWrapper<PkMatch> dupQuery = new QueryWrapper<>();
        dupQuery.eq("initiator_uid", currentUser.getUid())
                .eq("opponent_uid", opponentUid)
                .eq("status", 0)
                .gt("gmt_create", new Date(System.currentTimeMillis() - 60_000));
        if (pkMatchEntityService.count(dupQuery) > 0) {
            throw new StatusFailException("你已向该用户发送过PK邀请，请等待对方响应");
        }

        PkMatch pkMatch = new PkMatch();
        pkMatch.setProblemId(problem.getId())
                .setInitiatorUid(currentUser.getUid())
                .setOpponentUid(opponentUid)
                .setStatus(0);

        pkMatchEntityService.save(pkMatch);
        return pkMatch.getId();
    }

    /**
     * 响应PK邀请（接受或拒绝）
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public PkMatchVO respondToPkInvite(Long matchId, boolean accept) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();

        PkMatch pkMatch = pkMatchEntityService.getById(matchId);
        if (pkMatch == null) {
            throw new StatusFailException("PK对战不存在");
        }

        presenceManager.lockUsers(pkMatch.getInitiatorUid(), pkMatch.getOpponentUid());
        // The first read may predate a competing transaction; discard MyBatis session cache.
        sqlSessionTemplate.clearCache();
        pkMatch = pkMatchEntityService.getById(matchId);

        if (pkMatch.getStatus() != 0) {
            throw new StatusFailException("该PK邀请已失效");
        }

        PkMatchVO matchVO = pkMatchEntityService.getPkMatchById(matchId);
        if (!currentUser.getUid().equals(matchVO.getOpponentUid())) {
            throw new StatusFailException("你不是该邀请的接收者");
        }

        if (pkMatch.getGmtCreate() == null ||
                System.currentTimeMillis() - pkMatch.getGmtCreate().getTime() >= 60_000) {
            throw new StatusFailException("该PK邀请已失效");
        }

        if (accept) {
            lobbyManager.chooseProblem(matchVO.getProblemDisplayId(), pkMatch.getInitiatorUid(), pkMatch.getOpponentUid());
            presenceManager.requireAvailable(currentUser.getUid(), pkMatch.getInitiatorUid());
            // 接受前检查：当前用户是否有进行中的PK对战
            List<PkMatchVO> myActive = pkMatchEntityService.getActivePkMatchByUserId(currentUser.getUid());
            if (myActive != null && !myActive.isEmpty()) {
                throw new StatusFailException("你已有一场进行中的PK对战，请先结束");
            }

            pkMatch.setStatus(1);
            pkMatch.setStartTime(new Date());
        } else {
            pkMatch.setStatus(5);
        }
        if (!pkMatchEntityService.update(pkMatch, new QueryWrapper<PkMatch>()
                .eq("id", matchId).eq("status", 0).gt("gmt_create", new Date(System.currentTimeMillis() - 60_000)))) {
            throw new StatusFailException("该PK邀请已失效");
        }

        // 接受后清理双方的其他待处理邀请；拒绝只影响当前邀请。
        if (accept) {
            cancelOtherPendingInvites(pkMatch.getInitiatorUid(), matchId);
            cancelOtherPendingInvites(pkMatch.getOpponentUid(), matchId);
        }

        return pkMatchEntityService.getPkMatchById(matchId);
    }

    /**
     * 取消当前用户的其他待处理邀请
     * 接受后清理该用户的其他 status=0 邀请。
     */
    private void cancelOtherPendingInvites(String uid, Long excludeMatchId) {
        // 取消该用户作为发起者的其他待接受邀请 (status=0 → 6)
        QueryWrapper<PkMatch> initiatorQuery = new QueryWrapper<>();
        initiatorQuery.eq("initiator_uid", uid)
                .eq("status", 0)
                .ne("id", excludeMatchId);
        PkMatch updateAsInitiator = new PkMatch().setStatus(6);
        pkMatchEntityService.update(updateAsInitiator, initiatorQuery);

        // 取消该用户作为接收者的其他待接受邀请 (status=0 → 5)
        QueryWrapper<PkMatch> opponentQuery = new QueryWrapper<>();
        opponentQuery.eq("opponent_uid", uid)
                .eq("status", 0)
                .ne("id", excludeMatchId);
        PkMatch updateAsOpponent = new PkMatch().setStatus(5);
        pkMatchEntityService.update(updateAsOpponent, opponentQuery);
    }

    /**
     * 取消PK邀请（仅发起者可取消待接受的邀请）
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void cancelPkInvite(Long matchId) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();

        PkMatchVO matchVO = pkMatchEntityService.getPkMatchById(matchId);
        if (matchVO == null) {
            throw new StatusFailException("PK对战不存在");
        }
        presenceManager.lockUsers(matchVO.getInitiatorUid(), matchVO.getOpponentUid());
        sqlSessionTemplate.clearCache();
        matchVO = pkMatchEntityService.getPkMatchById(matchId);

        if (matchVO.getStatus() != 0) {
            throw new StatusFailException("只能取消待接受的PK邀请");
        }

        if (!currentUser.getUid().equals(matchVO.getInitiatorUid())) {
            throw new StatusFailException("只有邀请发起者才能取消");
        }

        PkMatch pkMatch = pkMatchEntityService.getById(matchId);
        pkMatch.setStatus(6);
        pkMatchEntityService.updateById(pkMatch);
    }

    /**
     * 投降
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public PkMatchVO surrenderPk(Long matchId) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();
        String myUid = currentUser.getUid();

        PkMatchVO matchVO = pkMatchEntityService.getPkMatchById(matchId);
        if (matchVO == null) {
            throw new StatusFailException("PK对战不存在");
        }
        presenceManager.lockUsers(matchVO.getInitiatorUid(), matchVO.getOpponentUid());
        sqlSessionTemplate.clearCache();
        matchVO = pkMatchEntityService.getPkMatchById(matchId);

        if (matchVO.getStatus() != 1) {
            throw new StatusFailException("该PK对战不在进行中");
        }

        if (!myUid.equals(matchVO.getInitiatorUid()) && !myUid.equals(matchVO.getOpponentUid())) {
            throw new StatusFailException("你不是该PK对战的参与者");
        }

        PkMatch pkMatch = pkMatchEntityService.getById(matchId);
        pkMatch.setSurrenderUid(myUid);
        pkMatch.setEndTime(new Date());

        // 确定胜者
        String winnerUid;
        if (myUid.equals(matchVO.getInitiatorUid())) {
            // 发起者投降，对手胜
            winnerUid = matchVO.getOpponentUid();
            pkMatch.setStatus(3); // 对手胜
        } else {
            // 对手投降，发起者胜
            winnerUid = matchVO.getInitiatorUid();
            pkMatch.setStatus(2); // 发起者胜
        }
        pkMatch.setWinnerUid(winnerUid);
        pkMatchEntityService.updateById(pkMatch);

        // 更新积分: 胜者+10, 投降者-2
        updatePkScores(matchVO.getInitiatorUid(), matchVO.getOpponentUid(), winnerUid);

        PkMatchVO result = pkMatchEntityService.getPkMatchById(matchId);
        computeScoreChanges(result);
        return result;
    }

    /**
     * 轮询获取PK对战状态（含AC检测和超时检测）
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public PkMatchVO getPkMatchStatus(Long matchId) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();
        String myUid = currentUser.getUid();

        PkMatchVO matchVO = pkMatchEntityService.getPkMatchById(matchId);
        if (matchVO == null) {
            throw new StatusFailException("PK对战不存在");
        }
        presenceManager.lockUsers(matchVO.getInitiatorUid(), matchVO.getOpponentUid());
        sqlSessionTemplate.clearCache();
        matchVO = pkMatchEntityService.getPkMatchById(matchId);

        if (!myUid.equals(matchVO.getInitiatorUid()) && !myUid.equals(matchVO.getOpponentUid())) {
            throw new StatusFailException("你不是该PK对战的参与者");
        }

        // 计算剩余秒数
        if (matchVO.getStatus() == 1 && matchVO.getStartTime() != null) {
            long elapsed = System.currentTimeMillis() - matchVO.getStartTime().getTime();
            long remaining = Math.max(0, 1200 - elapsed / 1000);
            matchVO.setRemainingSeconds(remaining);

            PkMatchVO acResult = checkAcAndEndMatch(matchVO);
            if (acResult != null) return acResult;

            // 检查超时
            if (remaining <= 0) {
                // 超时转平局
                PkMatch pkMatch = pkMatchEntityService.getById(matchId);
                pkMatch.setStatus(4);
                pkMatch.setEndTime(new Date(matchVO.getStartTime().getTime() + 1200 * 1000));
                pkMatchEntityService.updateById(pkMatch);

                matchVO.setStatus(4);
                matchVO.setRemainingSeconds(0L);

                // 平局不更新积分（delta=0）
                PkMatchVO refreshed = pkMatchEntityService.getPkMatchById(matchId);
                computeScoreChanges(refreshed);
                return refreshed;
            }

            matchVO.setRemainingSeconds(remaining);
        } else if (matchVO.getStatus() == 0) {
            if (matchVO.getGmtCreate() == null || System.currentTimeMillis() >= matchVO.getGmtCreate().getTime() + 60_000) {
                pkMatchEntityService.update(new PkMatch().setStatus(7), new QueryWrapper<PkMatch>().eq("id", matchId).eq("status", 0));
                matchVO.setStatus(7);
            }
            matchVO.setRemainingSeconds(null);
        } else {
            // 已结束的对战
            matchVO.setRemainingSeconds(0L);
            computeScoreChanges(matchVO);
        }

        return matchVO;
    }

    /**
     * 检查是否有参与者AC，若有则结束对战
     */
    private PkMatchVO checkAcAndEndMatch(PkMatchVO matchVO) {
        // 查询对战开始后双方在本题目的AC提交
        QueryWrapper<Judge> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("pid", matchVO.getProblemId())
                .in("uid", Arrays.asList(matchVO.getInitiatorUid(), matchVO.getOpponentUid()))
                .eq("status", Constants.Judge.STATUS_ACCEPTED.getStatus())
                .gt("submit_time", matchVO.getStartTime())
                .le("submit_time", new Date(matchVO.getStartTime().getTime() + 1_200_000))
                .orderByAsc("submit_time")
                .last("LIMIT 1");

        Judge acJudge = judgeEntityService.getOne(queryWrapper, false);

        if (acJudge != null) {
            PkMatch pkMatch = pkMatchEntityService.getById(matchVO.getId());
            String winnerUid = acJudge.getUid();
            pkMatch.setWinnerUid(winnerUid);
            pkMatch.setEndTime(new Date());

            if (winnerUid.equals(matchVO.getInitiatorUid())) {
                pkMatch.setStatus(2); // 发起者胜
                pkMatch.setInitiatorSubmitId(acJudge.getSubmitId());
            } else {
                pkMatch.setStatus(3); // 对手胜
                pkMatch.setOpponentSubmitId(acJudge.getSubmitId());
            }

            pkMatchEntityService.updateById(pkMatch);

            // 更新积分
            updatePkScores(matchVO.getInitiatorUid(), matchVO.getOpponentUid(), winnerUid);

            PkMatchVO result = pkMatchEntityService.getPkMatchById(matchVO.getId());
            result.setRemainingSeconds(
                    Math.max(0, 1200 - (System.currentTimeMillis() - matchVO.getStartTime().getTime()) / 1000)
            );
            computeScoreChanges(result);
            return result;
        }

        return null;
    }

    /**
     * 更新双方PK积分
     * 胜者+10，败者-2
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void finishExpiredMatch(Long matchId) throws StatusFailException {
        PkMatchVO match = pkMatchEntityService.getPkMatchById(matchId);
        if (match == null) return;
        presenceManager.lockUsers(match.getInitiatorUid(), match.getOpponentUid());
        sqlSessionTemplate.clearCache();
        match = pkMatchEntityService.getPkMatchById(matchId);
        if (match.getStatus() != 1 || match.getStartTime() == null ||
                System.currentTimeMillis() < match.getStartTime().getTime() + 1_200_000) return;
        if (checkAcAndEndMatch(match) == null) {
            pkMatchEntityService.update(new PkMatch().setStatus(4)
                    .setEndTime(new Date(match.getStartTime().getTime() + 1_200_000)),
                    new QueryWrapper<PkMatch>().eq("id", matchId).eq("status", 1));
        }
    }

    private void updatePkScores(String initiatorUid, String opponentUid, String winnerUid) {
        if (winnerUid == null) {
            // 平局，积分不变
            return;
        }

        String loserUid = winnerUid.equals(initiatorUid) ? opponentUid : initiatorUid;
        userRecordEntityService.updatePkScore(winnerUid, 10);
        userRecordEntityService.updatePkScore(loserUid, -2);
    }

    /**
     * 计算比分变化，填充到VO中
     */
    private void computeScoreChanges(PkMatchVO matchVO) {
        if (matchVO.getStatus() == 2) {
            // 发起者胜
            matchVO.setInitiatorScoreChange(10);
            matchVO.setOpponentScoreChange(-2);
        } else if (matchVO.getStatus() == 3) {
            // 对手胜
            matchVO.setInitiatorScoreChange(-2);
            matchVO.setOpponentScoreChange(10);
        } else if (matchVO.getStatus() == 4) {
            // 平局
            matchVO.setInitiatorScoreChange(0);
            matchVO.setOpponentScoreChange(0);
        }
    }

    /**
     * 获取当前用户活跃的PK对战
     */
    public PkMatchVO getMyActivePkMatch() {
        AccountProfile currentUser = getCurrentUser();
        List<PkMatchVO> list = pkMatchEntityService.getActivePkMatchByUserId(currentUser.getUid());
        return (list != null && !list.isEmpty()) ? list.get(0) : null;
    }

    /**
     * 获取当前用户待处理的邀请
     */
    public List<PkMatchVO> getMyPendingInvites() {
        AccountProfile currentUser = getCurrentUser();
        return pkMatchEntityService.getPendingPkMatchByUserId(currentUser.getUid());
    }

    /**
     * 获取当前用户所有待处理的邀请（包括发出的和收到的）
     */
    public List<PkMatchVO> getMyAllPendingInvites() {
        AccountProfile currentUser = getCurrentUser();
        return pkMatchEntityService.getMyAllPendingInvites(currentUser.getUid());
    }

    /**
     * 获取PK积分
     */
    public PkScoreVO getPkScore(String uid) {
        AccountProfile currentUser = getCurrentUser();
        String queryUid = (uid != null && !uid.isEmpty()) ? uid : currentUser.getUid();

        UserInfo userInfo = userInfoEntityService.getById(queryUid);
        if (userInfo == null) {
            return null;
        }

        PkScoreVO vo = new PkScoreVO();
        vo.setUid(queryUid);
        vo.setUsername(userInfo.getUsername());
        vo.setNickname(userInfo.getNickname());

        // 获取PK积分和统计
        QueryWrapper<PkMatch> totalQuery = new QueryWrapper<>();
        totalQuery.and(w -> w.eq("initiator_uid", queryUid).or().eq("opponent_uid", queryUid));
        long totalMatches = pkMatchEntityService.count(totalQuery);

        QueryWrapper<PkMatch> winQuery = new QueryWrapper<>();
        winQuery.eq("winner_uid", queryUid);
        long wins = pkMatchEntityService.count(winQuery);

        QueryWrapper<PkMatch> lossQuery = new QueryWrapper<>();
        lossQuery.and(w -> w.eq("initiator_uid", queryUid).or().eq("opponent_uid", queryUid))
                .in("status", Arrays.asList(2, 3))
                .ne("winner_uid", queryUid);
        long losses = pkMatchEntityService.count(lossQuery);

        QueryWrapper<PkMatch> drawQuery = new QueryWrapper<>();
        drawQuery.and(w -> w.eq("initiator_uid", queryUid).or().eq("opponent_uid", queryUid))
                .eq("status", 4);
        long draws = pkMatchEntityService.count(drawQuery);

        vo.setTotalMatches((int) totalMatches);
        vo.setWins((int) wins);
        vo.setLosses((int) losses);
        vo.setDraws((int) draws);

        // 从user_record读取pk_score
        vo.setPkScore(getCurrentPkScore(queryUid));

        return vo;
    }

    /**
     * 获取用户的当前PK积分
     */
    private Integer getCurrentPkScore(String uid) {
        top.hcode.hoj.pojo.entity.user.UserRecord userRecord = userRecordEntityService.getOne(
                new QueryWrapper<top.hcode.hoj.pojo.entity.user.UserRecord>().eq("uid", uid)
        );
        return userRecord != null && userRecord.getPkScore() != null ? userRecord.getPkScore() : 0;
    }

    /**
     * 搜索用户（用于邀请时搜索对手）
     */
    public List<Map<String, Object>> searchUsers(String keyword, Integer limit) throws StatusFailException {
        AccountProfile currentUser = getCurrentUser();
        if (limit == null || limit < 1) limit = 10;
        if (limit > 50) limit = 50; // 防止传入过大 limit 拖垮数据库

        QueryWrapper<UserInfo> queryWrapper = new QueryWrapper<>();
        queryWrapper
                .ne("uuid", currentUser.getUid())
                .and(w -> w.like("username", keyword).or().like("nickname", keyword))
                .last("LIMIT " + limit);

        queryWrapper.eq("status", 0);
        List<UserInfo> userList = userInfoEntityService.list(queryWrapper);
        Map<String, String> states = presenceManager.statuses(userList.stream().map(UserInfo::getUuid).collect(Collectors.toList()));

        return userList.stream().map(user -> {
            Map<String, Object> map = new HashMap<>();
            map.put("uid", user.getUuid());
            map.put("presence", states.get(user.getUuid()));
            map.put("username", user.getUsername());
            map.put("nickname", user.getNickname());
            map.put("avatar", user.getAvatar());
            map.put("pkScore", getCurrentPkScore(user.getUuid()));
            return map;
        }).collect(Collectors.toList());
    }

    /**
     * 获取PK历史
     */
    public IPage<PkMatchVO> getPkHistory(Integer limit, Integer currentPage) {
        AccountProfile currentUser = getCurrentUser();
        if (currentPage == null || currentPage < 1) currentPage = 1;
        if (limit == null || limit < 1) limit = 20;

        Page<PkMatchVO> page = new Page<>(currentPage, limit);
        IPage<PkMatchVO> history = pkMatchEntityService.getPkHistory(page, currentUser.getUid());
        history.getRecords().forEach(this::computeScoreChanges);
        return history;
    }
}
