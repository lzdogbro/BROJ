package top.hcode.hoj.controller.oj;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.pojo.vo.PkMatchVO;
import top.hcode.hoj.pojo.vo.PkScoreVO;
import top.hcode.hoj.service.oj.PkService;

import java.util.List;
import java.util.Map;

/**
 * @Description: PK对战接口
 */
@RestController
@RequestMapping("/api")
public class PkController {

    @Autowired
    private PkService pkService;

    @Autowired
    private top.hcode.hoj.manager.rating.RankingService ranking;

    private CommonResult<PkMatchVO> withLadder(CommonResult<PkMatchVO> result) {
        ranking.enrich(result.getData());
        return result;
    }

    @Autowired
    private top.hcode.hoj.manager.oj.PkLobbyManager lobby;

    public record InviteRequest(String problemId, String opponentUid, String selection) {}

    @GetMapping("/pk/lobby/users")
    @RequiresAuthentication
    public CommonResult<?> lobbyUsers(@RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "true") boolean onlineOnly,
            @RequestParam(defaultValue = "1") int currentPage, @RequestParam(defaultValue = "20") int limit) {
        String uid = ((top.hcode.hoj.shiro.AccountProfile) org.apache.shiro.SecurityUtils.getSubject().getPrincipal()).getUid();
        try {
            var page = lobby.users(uid, keyword, onlineOnly, currentPage, limit);
            page.getRecords().forEach(user -> user.put("ladderScore", ranking.ladderScore((String) user.get("uid"))));
            return CommonResult.successResponse(page);
        }
        catch (top.hcode.hoj.common.exception.StatusFailException e) {
            return CommonResult.errorResponse(e.getMessage(), top.hcode.hoj.common.result.ResultStatus.FAIL);
        }
    }

    @GetMapping("/pk/problems")
    @RequiresAuthentication
    public CommonResult<?> problems(@RequestParam(defaultValue = "") String keyword) {
        try { return CommonResult.successResponse(lobby.problems(keyword)); }
        catch (top.hcode.hoj.common.exception.StatusFailException e) {
            return CommonResult.errorResponse(e.getMessage(), top.hcode.hoj.common.result.ResultStatus.FAIL);
        }
    }

    @PostMapping("/pk/invite")
    @RequiresAuthentication
    public CommonResult<Long> createPkInvite(@RequestBody InviteRequest body) {
        String selection = body.selection() == null ? "custom" : body.selection();
        if (body.opponentUid() == null || body.opponentUid().isBlank() ||
                !("custom".equals(selection) || "random".equals(selection)) ||
                ("custom".equals(selection) && (body.problemId() == null || body.problemId().isBlank()))) {
            return CommonResult.errorResponse("请选择对手及有效的选题方式", top.hcode.hoj.common.result.ResultStatus.FAIL);
        }
        return pkService.createPkInvite("random".equals(selection) ? null : body.problemId(), body.opponentUid());
    }

    @PostMapping("/pk/respond")
    @RequiresAuthentication
    public CommonResult<PkMatchVO> respondToPkInvite(@RequestBody Map<String, Object> body) {
        Long matchId = Long.valueOf(body.get("matchId").toString());
        Boolean accept = (Boolean) body.get("accept");
        return withLadder(pkService.respondToPkInvite(matchId, accept));
    }

    @PostMapping("/pk/cancel")
    @RequiresAuthentication
    public CommonResult<Void> cancelPkInvite(@RequestBody Map<String, Object> body) {
        Long matchId = Long.valueOf(body.get("matchId").toString());
        return pkService.cancelPkInvite(matchId);
    }

    @PostMapping("/pk/surrender")
    @RequiresAuthentication
    public CommonResult<PkMatchVO> surrenderPk(@RequestBody Map<String, Object> body) {
        Long matchId = Long.valueOf(body.get("matchId").toString());
        return withLadder(pkService.surrenderPk(matchId));
    }

    @GetMapping("/pk/status")
    @RequiresAuthentication
    public CommonResult<PkMatchVO> getPkMatchStatus(@RequestParam Long matchId) {
        return withLadder(pkService.getPkMatchStatus(matchId));
    }

    @GetMapping("/pk/my-active")
    @RequiresAuthentication
    public CommonResult<PkMatchVO> getMyActivePkMatch() {
        return withLadder(pkService.getMyActivePkMatch());
    }

    @GetMapping("/pk/my-invites")
    @RequiresAuthentication
    public CommonResult<List<PkMatchVO>> getMyPendingInvites() {
        return pkService.getMyPendingInvites();
    }

    @GetMapping("/pk/my-all-invites")
    @RequiresAuthentication
    public CommonResult<List<PkMatchVO>> getMyAllPendingInvites() {
        return pkService.getMyAllPendingInvites();
    }

    @GetMapping("/pk/score")
    @RequiresAuthentication
    public CommonResult<PkScoreVO> getPkScore(@RequestParam(required = false) String uid) {
        var result = pkService.getPkScore(uid);
        if (result.getData() != null) result.getData().setLadderScore(ranking.ladderScore(result.getData().getUid()));
        return result;
    }

    @GetMapping("/pk/search-users")
    @RequiresAuthentication
    public CommonResult<List<Map<String, Object>>> searchUsers(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "10") Integer limit) {
        var result = pkService.searchUsers(keyword, limit);
        if (result.getData() != null) result.getData().forEach(user -> user.put("ladderScore", ranking.ladderScore((String) user.get("uid"))));
        return result;
    }

    @GetMapping("/pk/history")
    @RequiresAuthentication
    public CommonResult<IPage<PkMatchVO>> getPkHistory(
            @RequestParam(defaultValue = "20") Integer limit,
            @RequestParam(defaultValue = "1") Integer currentPage) {
        var result = pkService.getPkHistory(Math.max(1, Math.min(limit, 100)), Math.max(1, currentPage));
        if (result.getData() != null) result.getData().getRecords().forEach(ranking::enrich);
        return result;
    }
}
