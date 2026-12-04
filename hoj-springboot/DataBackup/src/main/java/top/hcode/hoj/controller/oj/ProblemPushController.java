package top.hcode.hoj.controller.oj;

import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.mapper.ProblemPushMapper;
import top.hcode.hoj.manager.oj.ProblemPushManager;
import top.hcode.hoj.utils.ShiroUtils;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/problem-push")
public class ProblemPushController {
    private final ProblemPushMapper mapper;
    private final ProblemPushManager manager;
    public ProblemPushController(ProblemPushMapper mapper, ProblemPushManager manager) { this.mapper = mapper; this.manager = manager; }

    @GetMapping("/users") @RequiresAuthentication @RequiresPermissions("problem_admin")
    public CommonResult<List<Map<String,Object>>> users(@RequestParam Long pid, @RequestParam(required=false, defaultValue="") String keyword) {
        return CommonResult.successResponse(mapper.findUsers(pid, keyword));
    }

    @PostMapping("/push") @RequiresAuthentication @RequiresPermissions("problem_admin")
    public CommonResult<Void> push(@RequestBody Map<String,Object> body) throws StatusFailException {
        Long pid;
        Date deadline;
        try {
            pid = Long.valueOf(String.valueOf(body.get("pid")));
            deadline = Date.from(Instant.parse(String.valueOf(body.get("deadline"))));
        } catch (RuntimeException e) {
            return CommonResult.errorResponse("题目或截止时间格式错误");
        }
        String operator = ShiroUtils.getProfile().getUid();
        Object raw = body.get("uids");
        List<String> uids = raw instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
        manager.push(pid, uids, deadline, operator);
        return CommonResult.successResponse();
    }

    @GetMapping("/my") @RequiresAuthentication
    public CommonResult<List<Map<String,Object>>> my() {
        return CommonResult.successResponse(mapper.findMyTodos(ShiroUtils.getProfile().getUid()));
    }
}
