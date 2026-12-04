package top.hcode.hoj.controller.oj;

import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.shiro.AccountProfile;

import java.util.HashMap;
import java.util.Map;

/**
 * 新手指引：只记录「这个用户是否已跳过/完成引导」。
 * 表里没有记录 = 还没看过，前端弹引导；有记录且 skipped=1 = 不再弹。
 * 「帮助」图标重新打开引导不会改动状态。
 */
@RestController
@RequestMapping("/api/guide")
public class GuideController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @GetMapping("/state")
    @RequiresAuthentication
    public CommonResult<Map<String, Object>> state() {
        AccountProfile profile = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        Integer skipped = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_guide WHERE uid = ? AND skipped = 1", Integer.class, profile.getUid());
        Map<String, Object> data = new HashMap<>();
        boolean done = skipped != null && skipped > 0;
        data.put("show", !done);
        data.put("skipped", done);
        return CommonResult.successResponse(data);
    }

    @PostMapping("/skip")
    @RequiresAuthentication
    public CommonResult<Void> skip() {
        AccountProfile profile = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        jdbcTemplate.update(
                "INSERT INTO user_guide (uid, skipped) VALUES (?, 1) ON DUPLICATE KEY UPDATE skipped = 1",
                profile.getUid());
        return CommonResult.successResponse();
    }
}
