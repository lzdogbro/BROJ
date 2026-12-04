package top.hcode.hoj.common.exception;

/**
 * 统一认证中心暂时不可用（网络失败、超时、非 200 响应）。
 *
 * 与 {@link StatusFailException} 的区别是语义：
 * - {@link StatusFailException}：认证中心明确拒绝（账号不存在/被禁/凭据错误），必须拒绝本次操作；
 * - 本异常：只是「问不到」，属于可用性问题，调用方应 fail-open 或提示稍后重试，
 *   绝不能据此判定账号被封而把用户踢下线。
 */
public class CasdoorUnavailableException extends StatusFailException {

    public CasdoorUnavailableException() {
        super("统一认证中心暂时不可用，请稍后重试");
    }

    public CasdoorUnavailableException(String message) {
        super(message);
    }
}
