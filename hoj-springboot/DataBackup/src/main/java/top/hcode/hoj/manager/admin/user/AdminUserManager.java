package top.hcode.hoj.manager.admin.user;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import top.hcode.hoj.utils.PasswordUtils;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.extern.slf4j.Slf4j;
import org.apache.shiro.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.dao.user.UserRecordEntityService;
import top.hcode.hoj.dao.user.UserRoleEntityService;
import top.hcode.hoj.dao.user.SessionEntityService;
import top.hcode.hoj.manager.msg.AdminNoticeManager;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.dto.AdminEditUserDTO;
import top.hcode.hoj.pojo.entity.user.Session;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.pojo.entity.user.UserRecord;
import top.hcode.hoj.pojo.entity.user.UserRole;
import top.hcode.hoj.pojo.vo.UserRolesVO;
import top.hcode.hoj.shiro.AccountProfile;
import top.hcode.hoj.utils.Constants;
import top.hcode.hoj.utils.RedisUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @Author: Himit_ZH
 * @Date: 2022/3/9 21:05
 * @Description:
 */
@Component
@Slf4j(topic = "hoj")
public class AdminUserManager {

    @jakarta.annotation.Resource
    private top.hcode.hoj.config.CasdoorProperties casdoor;

    @Autowired
    private top.hcode.hoj.manager.oj.CasdoorUserWriter casdoorUserWriter;


    @Autowired
    private UserRoleEntityService userRoleEntityService;

    @Autowired
    private UserInfoEntityService userInfoEntityService;

    @Autowired
    private AdminNoticeManager adminNoticeManager;

    @Autowired
    private UserRecordEntityService userRecordEntityService;

    @Autowired
    private SessionEntityService sessionEntityService;

    @Autowired
    private CasdoorIdentityMapper casdoorIdentities;

    @Autowired
    private RedisUtils redisUtils;

    public IPage<UserRolesVO> getUserList(Integer limit, Integer currentPage, Boolean onlyAdmin, String keyword) {
        if (currentPage == null || currentPage < 1) currentPage = 1;
        if (limit == null || limit < 1) limit = 10;
        if (keyword != null) {
            keyword = keyword.trim();
        }
        return userRoleEntityService.getUserList(limit, currentPage, keyword, onlyAdmin);
    }

    public void editUser(AdminEditUserDTO adminEditUserDto) throws StatusFailException {

        if (casdoor.isEnabled()) {
            UserInfo existing = userInfoEntityService.getById(adminEditUserDto.getUid());
            if (existing == null || Boolean.TRUE.equals(adminEditUserDto.getSetNewPwd())
                    || !Objects.equals(existing.getUsername(), adminEditUserDto.getUsername())
                    || !Objects.equals(existing.getEmail(), StrUtil.blankToDefault(adminEditUserDto.getEmail(), null)))
                throw new StatusFailException("用户名、邮箱和密码请在 Casdoor 管理；OJ 仅管理业务资料与权限");
        }
        String username = adminEditUserDto.getUsername();
        String uid = adminEditUserDto.getUid();
        String realname = adminEditUserDto.getRealname();
        String email = adminEditUserDto.getEmail();
        String password = adminEditUserDto.getPassword();
        int type = adminEditUserDto.getType();
        int status = adminEditUserDto.getStatus();
        boolean setNewPwd = adminEditUserDto.getSetNewPwd();

        String titleName = adminEditUserDto.getTitleName();
        String titleColor = adminEditUserDto.getTitleColor();

        if (!StringUtils.isEmpty(realname) && realname.length() > 50) {
            throw new StatusFailException("真实姓名的长度不能超过50位");
        }

        if (!StringUtils.isEmpty(titleName) && titleName.length() > 20) {
            throw new StatusFailException("头衔的长度建议不要超过20位");
        }

        if (!StringUtils.isEmpty(password) && (password.length() < 6 || password.length() > 20)) {
            throw new StatusFailException("密码长度建议为6~20位！");
        }

        if (username.length() > 20) {
            throw new StatusFailException("用户名长度建议不能超过20位!");
        }

        if (StrUtil.isBlank(email)) {
            email = null;
        } else {
            QueryWrapper<UserInfo> emailUserInfoQueryWrapper = new QueryWrapper<>();
            emailUserInfoQueryWrapper.select("uuid", "email")
                    .eq("email", email);
            UserInfo userInfo = userInfoEntityService.getOne(emailUserInfoQueryWrapper, false);
            if (userInfo != null && !Objects.equals(userInfo.getUuid(), adminEditUserDto.getUid())) {
                throw new StatusFailException("修改失败，邮箱已被使用，请重新设置其他邮箱！");
            }
        }

        UpdateWrapper<UserInfo> userInfoUpdateWrapper = new UpdateWrapper<>();
        userInfoUpdateWrapper.eq("uuid", uid)
                .set("username", username)
                .set("realname", realname)
                .set("email", email)
                .set(setNewPwd, "password", (setNewPwd ? PasswordUtils.encode(password) : null))
                .set("title_name", titleName)
                .set("title_color", titleColor)
                .set("status", status);
        boolean updateUserInfo = userInfoEntityService.update(userInfoUpdateWrapper);

        QueryWrapper<UserRole> userRoleQueryWrapper = new QueryWrapper<>();
        userRoleQueryWrapper.eq("uid", uid);
        UserRole userRole = userRoleEntityService.getOne(userRoleQueryWrapper, false);
        boolean changeUserRole = false;
        int oldType = userRole.getRoleId().intValue();
        if (userRole.getRoleId().intValue() != type) {
            userRole.setRoleId((long) type);
            changeUserRole = userRoleEntityService.updateById(userRole);
            if (type == 1000 || oldType == 1000) {
                // 新增或者去除超级管理员需要删除缓存
                String cacheKey = Constants.Account.SUPER_ADMIN_UID_LIST_CACHE.getCode();
                redisUtils.del(cacheKey);
            }
        }
        if (updateUserInfo && setNewPwd) {
            // 需要重新登录
            userRoleEntityService.deleteCache(uid, true);
        } else if (changeUserRole) {
            // 需要重新授权
            userRoleEntityService.deleteCache(uid, false);
        }

        if (changeUserRole) {
            // 获取当前登录的用户
            AccountProfile userRolesVo = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
            String title = "权限变更通知(Authority Change Notice)";
            String content = userRoleEntityService.getAuthChangeContent(oldType, type);
            adminNoticeManager.addSingleNoticeToUser(userRolesVo.getUid(), uid, title, content, "Sys");
        }

    }

    /**
     * 删除 OJ 账号：同一事务内清理角色、战绩、会话与 Casdoor 身份映射。
     * Casdoor 侧的账号刻意不删（它是 dogti 等业务共享的身份中心，本项目的应用凭据也不具备
     * 管理 IdP 用户的权限），但映射必须清掉，否则该 subject 会永久卡在「OJ 账号不存在」。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(List<String> deleteUserIdList) throws StatusFailException {
        if (deleteUserIdList == null || deleteUserIdList.isEmpty()) {
            throw new StatusFailException("请选择要删除的用户");
        }
        for (String uid : deleteUserIdList) {
            // 仅在统一认证模式下清理映射，避免纯本地部署也依赖 casdoor_identity 表
            if (casdoor.isEnabled()) {
                casdoorIdentities.deleteByUid(uid);
            }
            userRoleEntityService.remove(new QueryWrapper<UserRole>().eq("uid", uid));
            userRecordEntityService.remove(new QueryWrapper<UserRecord>().eq("uid", uid));
            sessionEntityService.remove(new QueryWrapper<Session>().eq("uid", uid));
        }
        boolean isOk = userInfoEntityService.removeByIds(deleteUserIdList);
        if (!isOk) {
            throw new StatusFailException("删除失败！");
        }
        AccountProfile userRolesVo = (AccountProfile) SecurityUtils.getSubject().getPrincipal();
        log.info("[{}],[{}],uidList:[{}],operatorUid:[{}],operatorUsername:[{}]",
                "Admin_User", "Delete", deleteUserIdList, userRolesVo.getUid(), userRolesVo.getUsername());
    }

    public void insertBatchUser(List<List<String>> users) throws StatusFailException {
        List<String> successUidList = new LinkedList<>();
        if (users != null) {
            HashSet<String> failedUserNameSet = new HashSet<>();
            for (List<String> user : users) {
                try {
                    String uuid = casdoor.isEnabled() ? addNewUserWithCasdoor(user) : addNewUser(user);
                    if (uuid != null) {
                        successUidList.add(uuid);
                    } else {
                        failedUserNameSet.add(user.get(0));
                    }
                } catch (Exception e) {
                    failedUserNameSet.add(user.get(0));
                }
            }
            // 异步同步系统通知
            if (successUidList.size() > 0) {
                adminNoticeManager.syncNoticeToNewRegisterBatchUser(successUidList);
            }
            if (failedUserNameSet.size() > 0) {
                int failedCount = failedUserNameSet.size();
                int successCount = users.size() - failedCount;
                String errMsg = "[导入结果] 成功数：" + successCount + ",  失败数：" + failedCount +
                        ",  失败的用户名：" + failedUserNameSet;
                throw new StatusFailException(errMsg);
            }
        } else {
            throw new StatusFailException("插入的用户数据不能为空！");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    /**
     * 统一认证模式下的批量导入：先在 Casdoor 建号，再建 OJ 账号与身份映射。
     * 字段顺序与原导入一致：用户名 / 密码 / 邮箱 / 真实姓名 / 性别 / 昵称 / 学校。
     * 密码留空时使用统一初始密码 br000000。
     */
    public String addNewUserWithCasdoor(List<String> user) throws StatusFailException {
        String name = user.get(0) == null ? "" : user.get(0).trim();
        if (!top.hcode.hoj.utils.UsernameUtils.isValid(name)) {
            throw new StatusFailException(top.hcode.hoj.utils.UsernameUtils.hint());
        }
        // CSV 里逗号后常带空格（Excel 导出），密码必须 trim，否则「 br000000」会被判为含空格
        String password = (user.size() > 1 && user.get(1) != null) ? user.get(1).trim() : "";
        if (password.isEmpty()) {
            password = "br000000";
        }
        if (password.length() < 8 || password.contains(" ")) {
            throw new StatusFailException("密码至少 8 位且不能含空格");
        }
        String email = (user.size() > 2 && !StringUtils.isEmpty(user.get(2))) ? user.get(2).trim() : null;
        String realname = user.size() > 3 ? user.get(3) : null;
        String gender = user.size() > 4 ? user.get(4) : null;
        String nickname = user.size() > 5 ? user.get(5) : null;
        String school = user.size() > 6 ? user.get(6) : null;

        // OJ 侧先查重，避免 Casdoor 建完号却因重名失败
        if (userInfoEntityService.count(new QueryWrapper<UserInfo>().eq("username", name)) > 0) {
            throw new StatusFailException("用户名已存在");
        }

        // 认证中心建号（内部会做 Casdoor 侧查重）
        String subject = casdoorUserWriter.create(name,
                StringUtils.isEmpty(nickname) ? name : nickname, password, email);

        String uuid = IdUtil.simpleUUID();
        UserInfo userInfo = new UserInfo()
                .setUuid(uuid)
                .setUsername(name)
                .setPassword("!casdoor")
                .setEmail(email);
        if (!StringUtils.isEmpty(realname)) {
            userInfo.setRealname(realname);
        }
        if (!StringUtils.isEmpty(nickname)) {
            userInfo.setNickname(nickname);
        }
        if (!StringUtils.isEmpty(school)) {
            userInfo.setSchool(school);
        }
        if (!StringUtils.isEmpty(gender)) {
            String g = gender.trim().toLowerCase();
            if ("male".equals(g) || "0".equals(g)) {
                userInfo.setGender("male");
            } else if ("female".equals(g) || "1".equals(g)) {
                userInfo.setGender("female");
            }
        }

        boolean okUser = userInfoEntityService.save(userInfo);
        boolean okRole = userRoleEntityService.save(new UserRole().setRoleId(1002L).setUid(uuid));
        boolean okRecord = userRecordEntityService.save(new UserRecord().setUid(uuid));
        if (!okUser || !okRole || !okRecord) {
            throw new StatusFailException("生成用户失败");
        }
        casdoorIdentities.insert(casdoor.getIssuer(), subject, uuid);
        return uuid;
    }

    public String addNewUser(List<String> user) throws StatusFailException {
        if (casdoor.isEnabled()) throw new StatusFailException("账号认证已迁移，请前往 Casdoor 认证中心操作");
        String uuid = IdUtil.simpleUUID();
        UserInfo userInfo = new UserInfo()
                .setUuid(uuid)
                .setUsername(user.get(0))
                .setPassword(PasswordUtils.encode(user.get(1)))
                .setEmail(user.size() <= 2 || StringUtils.isEmpty(user.get(2)) ? null : user.get(2));

        if (user.size() >= 4) {
            String realname = user.get(3);
            if (!StringUtils.isEmpty(realname)) {
                userInfo.setRealname(user.get(3));
            }
        }

        if (user.size() >= 5) {
            String gender = user.get(4);
            if ("male".equals(gender.toLowerCase()) || "0".equals(gender)) {
                userInfo.setGender("male");
            } else if ("female".equals(gender.toLowerCase()) || "1".equals(gender)) {
                userInfo.setGender("female");
            }
        }

        if (user.size() >= 6) {
            String nickname = user.get(5);
            if (!StringUtils.isEmpty(nickname)) {
                userInfo.setNickname(nickname);
            }
        }

        if (user.size() >= 7) {
            String school = user.get(6);
            if (!StringUtils.isEmpty(school)) {
                userInfo.setSchool(school);
            }
        }


        boolean result1 = userInfoEntityService.save(userInfo);
        UserRole userRole = new UserRole()
                .setRoleId(1002L)
                .setUid(uuid);
        boolean result2 = userRoleEntityService.save(userRole);
        UserRecord userRecord = new UserRecord().setUid(uuid);
        boolean result3 = userRecordEntityService.save(userRecord);
        if (!result1 || !result2 || !result3) {
            throw new StatusFailException("生成用户失败");
        }
        return uuid;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<Object, Object> generateUser(Map<String, Object> params) throws StatusFailException {
        if (casdoor.isEnabled()) throw new StatusFailException("账号认证已迁移，请前往 Casdoor 认证中心操作");

        String prefix = (String) params.getOrDefault("prefix", "");
        String suffix = (String) params.getOrDefault("suffix", "");
        int numberFrom = (int) params.getOrDefault("number_from", 1);
        int numberTo = (int) params.getOrDefault("number_to", 10);
        int passwordLength = (int) params.getOrDefault("password_length", 6);

        List<UserInfo> userInfoList = new LinkedList<>();
        List<UserRole> userRoleList = new LinkedList<>();
        List<UserRecord> userRecordList = new LinkedList<>();

        HashMap<String, Object> userInfo = new HashMap<>(); // 存储账号密码放入redis中，等待导出excel
        for (int num = numberFrom; num <= numberTo; num++) {
            String uuid = IdUtil.simpleUUID();
            String password = RandomUtil.randomString(passwordLength);
            String username = prefix + num + suffix;
            userInfoList.add(new UserInfo()
                    .setUuid(uuid)
                    .setUsername(username)
                    .setPassword(PasswordUtils.encode(password)));
            userInfo.put(username, password);
            userRoleList.add(new UserRole()
                    .setRoleId(1002L)
                    .setUid(uuid));
            userRecordList.add(new UserRecord().setUid(uuid));
        }
        boolean result1 = userInfoEntityService.saveBatch(userInfoList);
        boolean result2 = userRoleEntityService.saveBatch(userRoleList);
        boolean result3 = userRecordEntityService.saveBatch(userRecordList);
        if (result1 && result2 && result3) {
            String key = IdUtil.simpleUUID();
            redisUtils.hmset(key, userInfo, 1800); // 存储半小时
            // 异步同步系统通知
            List<String> uidList = userInfoList.stream().map(UserInfo::getUuid).collect(Collectors.toList());
            adminNoticeManager.syncNoticeToNewRegisterBatchUser(uidList);
            return MapUtil.builder().put("key", key).map();
        } else {
            throw new StatusFailException("生成指定用户失败！注意查看组合生成的用户名是否已有存在的！");
        }
    }
}