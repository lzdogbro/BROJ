package top.hcode.hoj.manager.sms;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.NacosSwitchConfig;
import top.hcode.hoj.config.WebConfig;

/**
 * 短信验证码发送。支持两种 provider：
 * - aliyun：阿里云短信（需要 AccessKey、签名、模板）
 * - log：仅开发联调使用，把验证码打到应用日志，不真正发送
 *
 * 配置来自 Nacos 的 hoj-web.yml，与 WebConfig 字段一一对应。
 */
@Slf4j(topic = "hoj")
@Component
@RefreshScope
public class SmsManager {

    @Autowired
    private NacosSwitchConfig nacosSwitchConfig;

    public boolean isOk() {
        WebConfig webConfig = nacosSwitchConfig.getWebConfig();
        if (webConfig == null || !Boolean.TRUE.equals(webConfig.getSmsEnabled())) {
            return false;
        }
        String provider = webConfig.getSmsProvider();
        if ("log".equalsIgnoreCase(provider)) {
            return true;
        }
        return StrUtil.isNotBlank(webConfig.getSmsAccessKeyId())
                && StrUtil.isNotBlank(webConfig.getSmsAccessKeySecret())
                && StrUtil.isNotBlank(webConfig.getSmsSignName())
                && StrUtil.isNotBlank(webConfig.getSmsTemplateCode());
    }

    public void sendCode(String phone, String code) throws StatusFailException {
        WebConfig webConfig = nacosSwitchConfig.getWebConfig();
        if (!isOk() || webConfig == null) {
            throw new StatusFailException("本站暂未配置短信服务，请联系管理员");
        }
        String provider = webConfig.getSmsProvider();
        if ("log".equalsIgnoreCase(provider)) {
            // 仅开发联调：不真正发送，验证码只写日志
            log.info("[SMS:log] {} -> {}", mask(phone), code);
            return;
        }
        String templateParamName = StrUtil.blankToDefault(webConfig.getSmsTemplateParamName(), "code");
        String templateParam = "{\"" + templateParamName + "\":\"" + code + "\"}";
        try {
            com.aliyun.teaopenapi.models.Config aliyunConfig = new com.aliyun.teaopenapi.models.Config()
                    .setAccessKeyId(webConfig.getSmsAccessKeyId())
                    .setAccessKeySecret(webConfig.getSmsAccessKeySecret())
                    .setEndpoint("dysmsapi.aliyuncs.com");
            com.aliyun.dysmsapi20170525.Client client = new com.aliyun.dysmsapi20170525.Client(aliyunConfig);
            com.aliyun.dysmsapi20170525.models.SendSmsRequest request =
                    new com.aliyun.dysmsapi20170525.models.SendSmsRequest()
                            .setPhoneNumbers(phone)
                            .setSignName(webConfig.getSmsSignName())
                            .setTemplateCode(webConfig.getSmsTemplateCode())
                            .setTemplateParam(templateParam);
            com.aliyun.dysmsapi20170525.models.SendSmsResponse response = client.sendSms(request);
            String responseCode = response.getBody() == null ? null : response.getBody().getCode();
            if (!"OK".equals(responseCode)) {
                String message = response.getBody() == null ? null : response.getBody().getMessage();
                log.error("短信发送失败: code={}, message={}, phone={}", responseCode, message, mask(phone));
                throw new StatusFailException("短信发送失败，请稍后重试");
            }
            log.info("短信已发送: {}", mask(phone));
        } catch (StatusFailException e) {
            throw e;
        } catch (Exception e) {
            // 不把上游响应/密钥写进日志
            log.error("短信发送异常: {}", e.getClass().getSimpleName());
            throw new StatusFailException("短信发送失败，请稍后重试");
        }
    }

    private static String mask(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
