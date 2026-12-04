package top.hcode.hoj.manager.ti;

public class TiException extends RuntimeException {
    public final int status;
    public TiException(int status, String message) { super(message); this.status = status; }
}
