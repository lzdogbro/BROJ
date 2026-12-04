package top.hcode.hoj.controller.oj;

import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.annotation.AnonApi;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.manager.rating.RankingService;
import top.hcode.hoj.shiro.AccountProfile;
import java.util.*;

@RestController
@RequestMapping("/api/rating")
public class RatingController {
    private final RankingService ranking;
    public RatingController(RankingService ranking) { this.ranking = ranking; }

    @AnonApi
    @GetMapping("/problems")
    public CommonResult<?> problems(@RequestParam(defaultValue = "1") int currentPage,
            @RequestParam(defaultValue = "30") int limit, @RequestParam(defaultValue = "") String searchUser) {
        return CommonResult.successResponse(ranking.rankPage(false, currentPage, limit, searchUser));
    }

    @AnonApi
    @GetMapping("/battles")
    public CommonResult<?> battles(@RequestParam(defaultValue = "1") int currentPage,
            @RequestParam(defaultValue = "30") int limit, @RequestParam(defaultValue = "") String searchUser) {
        return CommonResult.successResponse(ranking.rankPage(true, currentPage, limit, searchUser));
    }

    @AnonApi
    @GetMapping("/user")
    public CommonResult<?> user(@RequestParam String uid) {
        return CommonResult.successResponse(Map.of("ladderScore", ranking.ladderScore(uid)));
    }

    @AnonApi
    @GetMapping("/problem-values")
    public CommonResult<?> values(@RequestParam List<Long> pids) {
        if (pids.size() > 100) return CommonResult.errorResponse("一次最多查询100道题目");
        var s = ranking.snapshot();
        Map<Long, RankingService.ProblemRating> result = new HashMap<>();
        pids.forEach(pid -> { if (s.problems().containsKey(pid)) result.put(pid, s.problems().get(pid)); });
        return CommonResult.successResponse(result);
    }

    @RequiresAuthentication
    @GetMapping("/ladder-history")
    public CommonResult<?> history() {
        String uid = ((AccountProfile) SecurityUtils.getSubject().getPrincipal()).getUid();
        return CommonResult.successResponse(ranking.history(uid));
    }
}
