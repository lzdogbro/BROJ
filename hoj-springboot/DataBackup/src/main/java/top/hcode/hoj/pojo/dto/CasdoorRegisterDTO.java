package top.hcode.hoj.pojo.dto;

import lombok.Data;

/**
 * OJ 内注册表单：只收用户名、昵称（可选）、密码。
 * 账号实际创建在 Casdoor，OJ 不落密码。
 */
@Data
public class CasdoorRegisterDTO {

    private String username;

    private String displayName;

    private String password;
}
