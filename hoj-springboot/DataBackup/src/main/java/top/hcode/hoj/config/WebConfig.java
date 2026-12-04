package top.hcode.hoj.config;

import lombok.Data;
import top.hcode.hoj.utils.IpUtils;

/**
 * @Author Himit_ZH
 * @Date 2022/10/26
 */
@Data
public class WebConfig {

    // 邮箱配置
    private String emailUsername;

    private String emailPassword;

    private String emailHost;

    private Integer emailPort;

    private Boolean emailSsl = true;

    private String emailBGImg = "https://cdn.jsdelivr.net/gh/HimitZH/CDN/images/HCODE.png";

    // 短信配置（找回密码 / 绑定手机号）
    private Boolean smsEnabled = false;

    /** aliyun | log（log 仅用于开发联调，会把验证码打到日志） */
    private String smsProvider = "aliyun";

    private String smsAccessKeyId;

    private String smsAccessKeySecret;

    private String smsSignName;

    private String smsTemplateCode;

    private String smsRegionId = "cn-hangzhou";

    /** 短信模板里验证码的参数名，默认 code（模板形如：您的验证码为 ${code}） */
    private String smsTemplateParamName = "code";

    // 网站前端显示配置
    private String baseUrl = "http://" + IpUtils.getServiceIp();

    private String name = "菠萝 OJ";

    private String shortName = "BROJ";

    private String description;

    private Boolean register = true;

    private String recordName;

    private String recordUrl;

    private String projectName = "BROJ";

    private String projectUrl = "https://oj.lzdogbro.top";
}
