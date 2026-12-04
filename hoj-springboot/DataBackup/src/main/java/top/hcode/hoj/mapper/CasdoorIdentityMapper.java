package top.hcode.hoj.mapper;

import org.apache.ibatis.annotations.*;

@Mapper
public interface CasdoorIdentityMapper {
    @Select("SELECT subject FROM casdoor_identity WHERE issuer = #{issuer} AND uid = #{uid}")
    String findSubjectByIssuer(@Param("issuer") String issuer, @Param("uid") String uid);

    @Select("SELECT uid FROM casdoor_identity WHERE issuer = #{issuer} AND subject = #{subject}")
    String findUidByIssuer(@Param("issuer") String issuer, @Param("subject") String subject);

    @Select("SELECT issuer FROM casdoor_identity WHERE uid = #{uid} LIMIT 1")
    String findAnyIssuerByUid(@Param("uid") String uid);

    @Select("SELECT issuer FROM casdoor_identity WHERE subject = #{subject} LIMIT 1")
    String findAnyIssuerBySubject(@Param("subject") String subject);

    @Update("UPDATE casdoor_identity SET issuer = #{newIssuer} WHERE issuer = #{oldIssuer} AND uid = #{uid}")
    int updateIssuerByUid(@Param("oldIssuer") String oldIssuer, @Param("newIssuer") String newIssuer, @Param("uid") String uid);

    /**
     * 按 issuer+uid 查映射；查不到时跨 issuer 兜底并自愈。
     * 恢复异地备份、或 Casdoor 域名/端口变化后，映射的 issuer 会与当前配置不一致，
     * 原先直接返回 null 会让所有账号报「账号尚未完成迁移」。这里命中旧 issuer 时把它
     * 就地改成当前 issuer，下次登录即恢复正常。
     */
    default String findSubject(@Param("issuer") String issuer, @Param("uid") String uid) {
        String subject = findSubjectByIssuer(issuer, uid);
        if (subject != null) {
            return subject;
        }
        String oldIssuer = findAnyIssuerByUid(uid);
        if (oldIssuer == null || oldIssuer.equals(issuer)) {
            return null;
        }
        updateIssuerByUid(oldIssuer, issuer, uid);
        return findSubjectByIssuer(issuer, uid);
    }

    /** 按 issuer+subject 查 uid，查不到时跨 issuer 兜底并自愈（同上）。 */
    default String findUid(@Param("issuer") String issuer, @Param("subject") String subject) {
        String uid = findUidByIssuer(issuer, subject);
        if (uid != null) {
            return uid;
        }
        String oldIssuer = findAnyIssuerBySubject(subject);
        if (oldIssuer == null || oldIssuer.equals(issuer)) {
            return null;
        }
        updateIssuerByUid(oldIssuer, issuer, findUidByIssuer(oldIssuer, subject));
        return findUidByIssuer(issuer, subject);
    }

    @Insert("INSERT INTO casdoor_identity (issuer, subject, uid) VALUES (#{issuer}, #{subject}, #{uid})")
    int insert(@Param("issuer") String issuer, @Param("subject") String subject, @Param("uid") String uid);

    /** 对账用：列出某 issuer 下的全部映射。 */
    @Select("SELECT subject, uid FROM casdoor_identity WHERE issuer = #{issuer}")
    java.util.List<java.util.Map<String, Object>> listMappingsByIssuer(@Param("issuer") String issuer);

    /** 删除 OJ 账号时同步清理映射，避免残留行把该 uid 唯一键占死。 */
    @Delete("DELETE FROM casdoor_identity WHERE uid = #{uid}")
    int deleteByUid(@Param("uid") String uid);

    /** 清理指向已删除 OJ 账号的历史残留映射（按不可变 subject 定位）。 */
    @Delete("DELETE FROM casdoor_identity WHERE issuer = #{issuer} AND subject = #{subject}")
    int deleteBySubject(@Param("issuer") String issuer, @Param("subject") String subject);
}
