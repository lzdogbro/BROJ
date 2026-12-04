package top.hcode.hoj.utils;

import java.util.regex.Pattern;

/**
 * 用户名规则：
 * - 不含汉字：1-20 位字母、数字或下划线（保持原规则）
 * - 含汉字：必须全部是汉字，且 2-20 位（不允许汉字与字母/数字/下划线混排）
 */
public final class UsernameUtils {

    private static final Pattern ASCII = Pattern.compile("^[A-Za-z0-9_]{1,20}$");
    private static final Pattern CJK_ALL = Pattern.compile("^[\u4e00-\u9fa5]{2,20}$");
    private static final Pattern CJK_ANY = Pattern.compile("[\u4e00-\u9fa5]");

    private UsernameUtils() {
    }

    public static boolean isValid(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        if (CJK_ANY.matcher(name).find()) {
            return CJK_ALL.matcher(name).matches();
        }
        return ASCII.matcher(name).matches();
    }

    public static boolean containsCjk(String name) {
        return name != null && CJK_ANY.matcher(name).find();
    }

    public static String hint() {
        return "用户名需为 1-20 位字母、数字或下划线，或 2-20 位纯汉字";
    }
}
