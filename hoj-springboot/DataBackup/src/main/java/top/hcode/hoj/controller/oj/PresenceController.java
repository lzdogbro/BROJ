package top.hcode.hoj.controller.oj;

import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.common.result.ResultStatus;
import top.hcode.hoj.manager.presence.PresenceManager;
import top.hcode.hoj.shiro.AccountProfile;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/user/presence")
public class PresenceController {
    private final PresenceManager presence;
    public PresenceController(PresenceManager presence) { this.presence = presence; }
    private String uid() { return ((AccountProfile) SecurityUtils.getSubject().getPrincipal()).getUid(); }

    public record Heartbeat(String connectionId) {}
    public record Preference(String preference) {}
    public record Batch(List<String> uids) {}

    @PostMapping("/heartbeat")
    @RequiresAuthentication
    public CommonResult<Map<String, Object>> heartbeat(@RequestBody Heartbeat body) {
        try { return CommonResult.successResponse(presence.heartbeat(uid(), body.connectionId())); }
        catch (StatusFailException e) { return CommonResult.errorResponse(e.getMessage(), ResultStatus.FAIL); }
    }

    @GetMapping("/me")
    @RequiresAuthentication
    public CommonResult<Map<String, Object>> me() {
        try { return CommonResult.successResponse(presence.mine(uid())); }
        catch (StatusFailException e) { return CommonResult.errorResponse(e.getMessage(), ResultStatus.FAIL); }
    }

    @PutMapping("/preference")
    @RequiresAuthentication
    public CommonResult<Map<String, Object>> preference(@RequestBody Preference body) {
        try { return CommonResult.successResponse(presence.setPreference(uid(), body.preference())); }
        catch (StatusFailException e) { return CommonResult.errorResponse(e.getMessage(), ResultStatus.FAIL); }
    }

    @PostMapping("/batch")
    public CommonResult<Map<String, String>> batch(@RequestBody Batch body) {
        try { return CommonResult.successResponse(presence.statuses(body.uids())); }
        catch (StatusFailException e) { return CommonResult.errorResponse(e.getMessage(), ResultStatus.FAIL); }
    }
}
