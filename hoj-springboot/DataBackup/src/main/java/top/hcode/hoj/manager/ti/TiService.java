package top.hcode.hoj.manager.ti;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.hcode.hoj.shiro.AccountProfile;
import top.hcode.hoj.utils.ShiroUtils;

import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TiService {
    private final JdbcTemplate db;
    private static final List<String> ROLES = List.of("USER", "TEACHER", "ADMIN", "SUPER_ADMIN");
    private static final Set<String> TYPES = Set.of("SINGLE", "MULTIPLE", "JUDGE", "BLANK", "SHORT_ANSWER");

    public record Actor(String uid, String username, String avatar, String role) {
        public boolean teacher() { return !role.equals("USER"); }
        public boolean admin() { return role.equals("ADMIN") || role.equals("SUPER_ADMIN"); }
        public boolean root() { return role.equals("SUPER_ADMIN"); }
    }
    public Actor actor() {
        AccountProfile p = ShiroUtils.getProfile();
        if (p == null) throw new TiException(401, "请先登录");
        Map<String,Object> u = one("select uuid,username,avatar,status from user_info where uuid=?", p.getUid());
        if (u == null || number(u.get("status")) != 0) throw new TiException(403, "账号不可用");
        Map<String,Object> r = one("select role,disabled from ti_role where uid=?", p.getUid());
        if (r != null && number(r.get("disabled")) != 0) throw new TiException(403, "鲸小有题账号已停用");
        // Existing OJ root bootstraps site administration; other OJ roles grant no Dogti privileges.
        boolean root = db.queryForObject("select count(*) from user_role ur join role r on r.id=ur.role_id where ur.uid=? and r.role='root'", Long.class, p.getUid()) > 0;
        String role = root ? "SUPER_ADMIN" : r == null ? "USER" : String.valueOf(r.get("role"));
        return new Actor(p.getUid(), String.valueOf(u.get("username")), Objects.toString(u.get("avatar"), ""), role);
    }
    private void teacher(Actor a) { if (!a.teacher()) throw new TiException(403, "需要教师权限"); }
    private void owner(Actor a, Object uid) { teacher(a); if (!a.admin() && !a.uid().equals(uid)) throw new TiException(403, "只能管理自己创建的内容"); }
    private void audit(Actor a, String action, Object id, String detail) {
        db.update("insert into ti_audit(actor_uid,action,target_id,detail) values(?,?,?,?)", a.uid(),action,String.valueOf(id),detail);
    }
    private Map<String,Object> one(String sql, Object... args) {
        var rows = db.query(sql, (rs, index) -> {
            Map<String,Object> row = new LinkedHashMap<>();
            var meta = rs.getMetaData();
            for (int i=1; i<=meta.getColumnCount(); i++) {
                // MySQL DATETIME getObject() returns LocalDateTime, not Timestamp.
                // getTimestamp() applies the driver's configured connection timezone.
                Object value = meta.getColumnType(i)==Types.TIMESTAMP ? rs.getTimestamp(i) : rs.getObject(i);
                row.put(meta.getColumnLabel(i),value);
            }
            return row;
        }, args);
        return rows.isEmpty() ? null : rows.getFirst();
    }
    private Map<String,Object> required(String table, long id) {
        // table names are internal constants, never user input.
        Map<String,Object> row = one("select * from " + table + " where id=?",id);
        if (row == null || number(row.getOrDefault("deleted",0)) != 0) throw new TiException(404,"记录不存在");
        return row;
    }
    private long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        db.update(c -> { var s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS); for(int i=0;i<args.length;i++) s.setObject(i+1,args[i]); return s; },keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }
    static int number(Object x) { return x == null ? 0 : ((Number)x).intValue(); }
    private static String text(Map<String,Object> b, String name, int max, boolean required) {
        Object raw = b.get(name);
        if (raw != null && !(raw instanceof String)) throw new TiException(400,"字段格式错误："+name);
        String value = Objects.toString(raw, "").trim();
        if ((required && value.isBlank()) || value.length() > max) throw new TiException(400,"请检查字段："+name);
        return value;
    }
    private static long id(Object x) { try { long v = Long.parseLong(String.valueOf(x)); if(v>0) return v; } catch(Exception ignored) {} throw new TiException(400,"无效编号"); }
    private static List<String> strings(Object x) {
        if (!(x instanceof List<?> list) || list.size()>100) throw new TiException(400,"答案或名单格式错误");
        List<String> result = new ArrayList<>();
        for(Object v:list) { if(!(v instanceof String s) || s.length()>20000) throw new TiException(400,"答案过长或格式错误"); result.add(s); }
        return result;
    }
    private static List<Map<String,Object>> objects(Object x) {
        return JSONUtil.toList(JSONUtil.parseArray(x), (Class<Map<String,Object>>)(Class<?>)Map.class);
    }
    private static Map<String,Object> jsonMap(Object x) { return new LinkedHashMap<>(JSONUtil.parseObj(x)); }
    private static List<Map<String,Object>> questions(Map<String,Object> row) { return objects(row.get("questions_json")); }
    private static Timestamp date(Object x) { if(x==null || "".equals(x)) return null; try{return Timestamp.from(Instant.parse(x.toString()));}catch(Exception e){throw new TiException(400,"时间格式错误");} }
    private static BigDecimal decimal(Object x) { try{return new BigDecimal(String.valueOf(x));}catch(Exception e){throw new TiException(400,"分数格式错误");} }
    private static boolean published(Map<String,Object> r) { return number(r.get("published"))==1; }

    public Map<String,Object> settings() {
        var row=one("select settings_json from ti_setting where id=1");
        return row==null ? new LinkedHashMap<>(Map.of("name","鲸小有题","logo","","description","练习、考试与人工阅卷","color","#1677ff")) : jsonMap(row.get("settings_json"));
    }
    @Transactional
    public void settings(Map<String,Object> body) {
        Actor a=actor(); if(!a.root()) throw new TiException(403,"仅超级管理员可配置品牌");
        String name=text(body,"name",60,true), logo=text(body,"logo",1000,false), description=text(body,"description",300,false), color=text(body,"color",7,true);
        if(!color.matches("#[0-9a-fA-F]{6}")) throw new TiException(400,"颜色格式错误");
        if(!logo.isEmpty() && !(logo.startsWith("https://") || logo.matches("/(?!/)[^\\\\\\r\\n]*"))) throw new TiException(400,"Logo 请使用 HTTPS 或本站路径");
        db.update("insert into ti_setting(id,settings_json,updated_by) values(1,?,?) on duplicate key update settings_json=values(settings_json),updated_by=values(updated_by),updated_at=now(3)",JSONUtil.toJsonStr(Map.of("name",name,"logo",logo,"description",description,"color",color)),a.uid());
        audit(a,"SETTINGS",1,name);
    }
    public Map<String,Object> listQuestions(String keyword, String type, int page, boolean manage) {
        Actor a=actor(); if(manage) teacher(a);
        String where=" deleted=0"; List<Object> args=new ArrayList<>();
        if(manage && !a.admin()){where+=" and owner_uid=?";args.add(a.uid());}
        if(!manage) where+=" and published=1";
        if(keyword!=null && !keyword.isBlank()){where+=" and title like ?";args.add("%"+keyword.trim()+"%");}
        if(type!=null && !type.isBlank()){where+=" and type=?";args.add(type);}
        long total=db.queryForObject("select count(*) from ti_question where"+where,Long.class,args.toArray());
        args.add((Math.max(1,page)-1)*20);
        var rows=db.queryForList("select id,title,type,difficulty,score,published,owner_uid from ti_question where"+where+" order by id desc limit 20 offset ?",args.toArray());
        return Map.of("records",rows,"total",total);
    }
    public Map<String,Object> question(long id, boolean manage) {
        Actor a=actor(); var row=required("ti_question",id);
        if(manage) owner(a,row.get("owner_uid")); else if(!published(row)) throw new TiException(404,"题目尚未发布");
        var q=snapshot(row); if(!manage){q.remove("answer");q.remove("analysis");} return q;
    }
    private static Map<String,Object> snapshot(Map<String,Object> row) {
        Map<String,Object> q=new LinkedHashMap<>();
        for(String field:List.of("id","title","type","difficulty","content","analysis","score","published")) q.put(field,row.get(field));
        q.put("options",JSONUtil.parseArray(row.get("options_json"))); q.put("answer",JSONUtil.parseArray(row.get("answer_json"))); return q;
    }
    @Transactional
    public long saveQuestion(Long qid, Map<String,Object> b) {
        Actor a=actor(); teacher(a); if(qid!=null) owner(a,required("ti_question",qid).get("owner_uid"));
        String title=text(b,"title",200,true), type=text(b,"type",20,true), content=text(b,"content",50000,true), difficulty=text(b,"difficulty",12,true), analysis=text(b,"analysis",50000,false);
        if(!TYPES.contains(type) || !Set.of("EASY","MEDIUM","HARD").contains(difficulty)) throw new TiException(400,"题型或难度无效");
        BigDecimal score=decimal(b.get("score")); TiGrading.checkScore(score,new BigDecimal("1000")); if(score.signum()==0) throw new TiException(400,"满分必须大于零");
        List<String> options=strings(b.getOrDefault("options",List.of())), answer=strings(b.getOrDefault("answer",List.of()));
        if(type.equals("SINGLE") || type.equals("MULTIPLE")) {
            if(options.size()<2 || options.size()>10 || options.stream().anyMatch(String::isBlank)) throw new TiException(400,"请输入 2～10 个非空选项");
            if(answer.isEmpty() || new HashSet<>(answer).size()!=answer.size() || (type.equals("SINGLE") && answer.size()!=1)) throw new TiException(400,"请选择正确答案");
            for(String v:answer) if(!v.matches("[0-9]") || Integer.parseInt(v)>=options.size()) throw new TiException(400,"答案必须对应选项");
        } else if(type.equals("JUDGE") && (answer.size()!=1 || !Set.of("true","false").contains(answer.getFirst()))) throw new TiException(400,"请选择判断题答案");
        int pub=Boolean.TRUE.equals(b.get("published")) ? 1:0;
        if(qid==null) qid=insert("insert into ti_question(owner_uid,title,type,difficulty,content,options_json,answer_json,analysis,score,published) values(?,?,?,?,?,?,?,?,?,?)",a.uid(),title,type,difficulty,content,JSONUtil.toJsonStr(options),JSONUtil.toJsonStr(answer),analysis,score,pub);
        else db.update("update ti_question set title=?,type=?,difficulty=?,content=?,options_json=?,answer_json=?,analysis=?,score=?,published=?,updated_at=now(3) where id=?",title,type,difficulty,content,JSONUtil.toJsonStr(options),JSONUtil.toJsonStr(answer),analysis,score,pub,qid);
        audit(a,"QUESTION_SAVE",qid,title); return qid;
    }
    @Transactional
    public void deleteQuestion(long id) { Actor a=actor();owner(a,required("ti_question",id).get("owner_uid"));db.update("update ti_question set deleted=1 where id=?",id);audit(a,"QUESTION_DELETE",id,""); }

    public List<Map<String,Object>> sets(boolean manage) {
        Actor a=actor(); if(manage) teacher(a);
        String where=manage ? (a.admin()?"":" and owner_uid=?") : " and published=1 and (kind='LIST' or exists(select 1 from ti_set_user u where u.set_id=ti_set.id and u.uid=?))";
        Object[] args=manage && a.admin() ? new Object[]{}:new Object[]{a.uid()};
        return db.queryForList("select id,title,description,kind,published,starts_at,ends_at,duration_minutes,owner_uid from ti_set where deleted=0"+where+" order by id desc limit 200",args);
    }
    private void accessSet(Actor a, Map<String,Object> row) {
        if(!published(row)) throw new TiException(404,"题单未发布");
        if(!"LIST".equals(row.get("kind")) && db.queryForObject("select count(*) from ti_set_user where set_id=? and uid=?",Long.class,row.get("id"),a.uid())==0) throw new TiException(403,"未分配给你的练习或考试");
    }
    public Map<String,Object> set(long sid, boolean manage) {
        Actor a=actor(); var row=required("ti_set",sid); if(manage) owner(a,row.get("owner_uid")); else accessSet(a,row);
        var result=new LinkedHashMap<>(row); result.remove("questions_json");
        var qs=questions(row);
        if(!manage) qs=qs.stream().map(q->new LinkedHashMap<String,Object>(Map.of("id",q.get("id"),"title",q.get("title"),"type",q.get("type"),"score",q.get("score")))).map(q->(Map<String,Object>)q).toList();
        result.put("questions",qs);
        if(manage) result.put("usernames", db.queryForList("select u.username from ti_set_user t join user_info u on convert(u.uuid using utf8mb4) collate utf8mb4_general_ci=t.uid where t.set_id=?",String.class,sid));
        return result;
    }
    @Transactional
    public long saveSet(Long sid, Map<String,Object> b) {
        Actor a=actor(); teacher(a);
        if(sid!=null){owner(a,required("ti_set",sid).get("owner_uid")); if(db.queryForObject("select count(*) from ti_attempt where set_id=?",Long.class,sid)>0) throw new TiException(400,"已有答卷的题单不能修改，请新建副本");}
        String kind=text(b,"kind",16,true),title=text(b,"title",200,true),description=text(b,"description",10000,false);
        if(!Set.of("LIST","PRACTICE","EXAM").contains(kind)) throw new TiException(400,"题单类型无效");
        if(kind.equals("EXAM") && !a.admin()) throw new TiException(403,"考试由管理员创建");
        if(!(b.get("questionIds") instanceof List<?> ids) || ids.isEmpty() || ids.size()>100) throw new TiException(400,"请选择 1～100 道题");
        List<Map<String,Object>> qs=new ArrayList<>(); Set<Long> seen=new HashSet<>();
        for(Object qid:ids){long q=id(qid);if(!seen.add(q))throw new TiException(400,"题目不能重复");var r=required("ti_question",q);if(!published(r))owner(a,r.get("owner_uid"));qs.add(snapshot(r));}
        List<String> names=strings(b.getOrDefault("usernames",List.of()));List<String> uids=new ArrayList<>();
        for(String name:new LinkedHashSet<>(names)){var u=one("select uuid from user_info where username=? and status=0",name.trim());if(u==null)throw new TiException(400,"用户不存在或不可用："+name);uids.add(u.get("uuid").toString());}
        boolean pub=Boolean.TRUE.equals(b.get("published"));if(!kind.equals("LIST") && uids.isEmpty())throw new TiException(400,"请选择练习或考试的参与用户");
        Timestamp start=date(b.get("startsAt")),end=date(b.get("endsAt"));
        if(end!=null && ((start!=null && !end.after(start)) || end.before(Timestamp.from(Instant.now()))))throw new TiException(400,"截止时间必须晚于开始时间和当前时间");
        int duration=number(b.getOrDefault("durationMinutes",0));if(duration<0 || duration>1440 || (kind.equals("EXAM") && (duration==0 || start==null || end==null)))throw new TiException(400,"考试需设置时间窗口和 1～1440 分钟时长");
        if(sid==null)sid=insert("insert into ti_set(owner_uid,title,description,kind,published,duration_minutes,starts_at,ends_at,questions_json) values(?,?,?,?,?,?,?,?,?)",a.uid(),title,description,kind,pub?1:0,duration,start,end,JSONUtil.toJsonStr(qs));
        else db.update("update ti_set set title=?,description=?,kind=?,published=?,duration_minutes=?,starts_at=?,ends_at=?,questions_json=?,updated_at=now(3) where id=?",title,description,kind,pub?1:0,duration,start,end,JSONUtil.toJsonStr(qs),sid);
        db.update("delete from ti_set_user where set_id=?",sid); for(String uid:uids)db.update("insert into ti_set_user(set_id,uid) values(?,?)",sid,uid);
        audit(a,"SET_SAVE",sid,title);return sid;
    }

    @Transactional
    public void deleteSet(long id) {
        Actor a=actor();owner(a,required("ti_set",id).get("owner_uid"));
        db.update("update ti_set set deleted=1 where id=?",id);audit(a,"SET_DELETE",id,"");
    }

    @Transactional
    public long start(Map<String,Object> body) {
        Actor a=actor(); List<Map<String,Object>> qs; Long sid=null;String title,reviewer,kind="PRACTICE";Timestamp deadline=null;
        if(body.get("setId")!=null){sid=id(body.get("setId"));var set=one("select * from ti_set where id=? and deleted=0 for update",sid);if(set==null)throw new TiException(404,"题单不存在");accessSet(a,set);
            // Serialize starts for a set to prevent duplicate exam papers.
            var previous=one("select id,status from ti_attempt where uid=? and set_id=? order by id desc limit 1",a.uid(),sid);
            if(previous!=null && ("DRAFT".equals(previous.get("status")) || "EXAM".equals(set.get("kind")))) return ((Number)previous.get("id")).longValue();
            Timestamp now=Timestamp.from(Instant.now()); if(set.get("starts_at") instanceof Timestamp t && t.after(now))throw new TiException(400,"尚未开始");
            if(set.get("ends_at") instanceof Timestamp t){if(!t.after(now))throw new TiException(400,"已截止");deadline=t;}
            int minutes=number(set.get("duration_minutes"));if(minutes>0){Timestamp t=Timestamp.from(Instant.now().plusSeconds(minutes*60L));if(deadline==null || t.before(deadline))deadline=t;}
            qs=questions(set);title=set.get("title").toString();reviewer=set.get("owner_uid").toString();kind=set.get("kind").toString();
        }else{var q=required("ti_question",id(body.get("questionId")));if(!published(q))throw new TiException(404,"题目未发布");qs=List.of(snapshot(q));title=q.get("title").toString();reviewer=q.get("owner_uid").toString();}
        BigDecimal maximum=qs.stream().map(q->decimal(q.get("score"))).reduce(BigDecimal.ZERO,BigDecimal::add);
        return insert("insert into ti_attempt(uid,reviewer_uid,set_id,title,kind,questions_json,answers_json,grades_json,max_score,deadline,exam_key) values(?,?,?,?,?,?,?, ?,?,?,?)",a.uid(),reviewer,sid,title,kind,JSONUtil.toJsonStr(qs),"{}","{}",maximum,deadline,kind.equals("EXAM")?a.uid()+":"+sid:null);
    }
    private Map<String,Object> attemptRow(long id) {var r=one("select * from ti_attempt where id=? for update",id);if(r==null)throw new TiException(404,"答卷不存在");return r;}
    private void ownAttempt(Actor a, Map<String,Object> r) {if(!a.uid().equals(r.get("uid")))throw new TiException(403,"不能操作他人的答卷");}
    private boolean expired(Map<String,Object> r) {return r.get("deadline") instanceof Timestamp t && !t.toInstant().isAfter(Instant.now());}
    private boolean answersVisible(Map<String,Object> r) {
        if ("DRAFT".equals(r.get("status"))) return false;
        if (!"EXAM".equals(r.get("kind"))) return true;
        Object setId = r.get("set_id");
        if (setId == null) return false;
        List<Timestamp> ends = db.queryForList("select ends_at from ti_set where id=?", Timestamp.class, setId);
        return !ends.isEmpty() && ends.getFirst() != null && !ends.getFirst().toInstant().isAfter(Instant.now());
    }
    private void finalizeAttempt(Map<String,Object> r) {
        if(!"DRAFT".equals(r.get("status")))return;
        Map<String,Object> answers=jsonMap(r.get("answers_json")), grades=new LinkedHashMap<>();boolean pending=false;BigDecimal total=BigDecimal.ZERO;
        for(var q:questions(r)) {
            String key=q.get("id").toString(),type=q.get("type").toString();List<String> ans=strings(answers.getOrDefault(key,List.of()));
            Map<String,Object> g=new LinkedHashMap<>();boolean manual=TiGrading.manual(type);pending|=manual;
            BigDecimal score=manual?BigDecimal.ZERO:TiGrading.grade(type,strings(q.get("answer")),ans,decimal(q.get("score")));
            g.put("status",manual?"PENDING":"GRADED");g.put("score",score);g.put("comment","");grades.put(key,g);total=total.add(score);
        }
        String status=pending?"PENDING":"GRADED";
        db.update("update ti_attempt set grades_json=?,score=?,status=?,submitted_at=now(3),updated_at=now(3) where id=?",JSONUtil.toJsonStr(grades),total,status,r.get("id"));
        r.put("grades_json",JSONUtil.toJsonStr(grades));r.put("score",total);r.put("status",status);
    }
    @Transactional
    public Map<String,Object> attempt(long id) {
        Actor a=actor();var r=attemptRow(id);boolean own=a.uid().equals(r.get("uid"));
        if(!own){owner(a,r.get("reviewer_uid"));if("DRAFT".equals(r.get("status")))throw new TiException(403,"答卷尚未提交");}
        if(expired(r))finalizeAttempt(r);
        var out=new LinkedHashMap<>(r);out.remove("questions_json");out.remove("answers_json");out.remove("grades_json");
        var qs=questions(r);if(!answersVisible(r))for(var q:qs){q.remove("answer");q.remove("analysis");}
        out.put("questions",qs);out.put("answers",jsonMap(r.get("answers_json")));out.put("grades",jsonMap(r.get("grades_json")));out.put("canReview",!own && a.teacher());
        return out;
    }
    @Transactional
    public void saveAnswers(long id, Map<String,Object> body, boolean submit) {
        Actor a=actor();var r=attemptRow(id);ownAttempt(a,r);
        if(!"DRAFT".equals(r.get("status")))return;
        if(expired(r)){finalizeAttempt(r);return;}
        Map<String,Object> answers=new LinkedHashMap<>();Object value=body.get("answers");if(!(value instanceof Map<?,?> map))throw new TiException(400,"答案格式错误");
        for(var q:questions(r)){String key=q.get("id").toString();List<String> ans=strings(map.containsKey(key)?map.get(key):List.of());String type=q.get("type").toString();
            if(ans.size()>10 || (!type.equals("MULTIPLE") && !type.equals("BLANK") && ans.size()>1))throw new TiException(400,"答案数量无效");
            answers.put(key,ans);
        }
        String json=JSONUtil.toJsonStr(answers);if(json.length()>200000)throw new TiException(400,"答卷内容过长");
        db.update("update ti_attempt set answers_json=?,updated_at=now(3) where id=?",json,id);r.put("answers_json",json);
        if(submit)finalizeAttempt(r);
    }
    @Transactional
    public void expire(long id) {var r=attemptRow(id);if(expired(r))finalizeAttempt(r);}
    public List<Long> expiredIds() {return db.queryForList("select id from ti_attempt where status='DRAFT' and deadline<=now(3) limit 100",Long.class);}
    public List<Map<String,Object>> attempts(boolean review) {
        Actor a=actor();if(review)teacher(a);
        String where=review?(a.admin()?"t.status<>'DRAFT'":"t.status<>'DRAFT' and t.reviewer_uid=?"):"t.uid=?";
        Object[] args=review&&a.admin()?new Object[]{}:new Object[]{a.uid()};
        return db.queryForList("select t.id,t.title,t.uid,u.username,t.status,t.score,t.max_score,t.started_at,t.submitted_at,t.deadline from ti_attempt t left join user_info u on convert(u.uuid using utf8mb4) collate utf8mb4_general_ci=t.uid where "+where+" order by t.id desc limit 200",args);
    }
    @Transactional
    public void review(long aid, Map<String,Object> b) {
        Actor a=actor();var r=attemptRow(aid);owner(a,r.get("reviewer_uid"));if(a.uid().equals(r.get("uid")))throw new TiException(403,"不能批改自己的答卷");if("DRAFT".equals(r.get("status")))throw new TiException(400,"尚未交卷");
        String key=String.valueOf(id(b.get("questionId")));var q=questions(r).stream().filter(x->key.equals(x.get("id").toString())).findFirst().orElseThrow(()->new TiException(400,"此题不在答卷内"));
        if(!TiGrading.manual(q.get("type").toString()))throw new TiException(400,"客观题自动判分");
        BigDecimal score=decimal(b.get("score"));TiGrading.checkScore(score,decimal(q.get("score")));String comment=text(b,"comment",5000,false);
        var grades=jsonMap(r.get("grades_json"));grades.put(key,Map.of("score",score,"status","GRADED","comment",comment,"reviewer",a.username()));
        BigDecimal total=BigDecimal.ZERO;boolean pending=false;for(Object value:grades.values()){var g=jsonMap(value);total=total.add(decimal(g.get("score")));pending|="PENDING".equals(g.get("status"));}
        db.update("update ti_attempt set grades_json=?,score=?,status=?,updated_at=now(3) where id=?",JSONUtil.toJsonStr(grades),total,pending?"PENDING":"GRADED",aid);
        audit(a,"REVIEW",aid,key+":"+score);
    }
    public List<Map<String,Object>> mistakes() {
        Actor a=actor();var rows=db.queryForList("select id,questions_json,grades_json from ti_attempt where uid=? and status<>'DRAFT' order by id desc limit 200",a.uid());
        Map<String,Map<String,Object>> result=new LinkedHashMap<>();Set<String> seen=new HashSet<>();
        for(var r:rows){var grades=jsonMap(r.get("grades_json"));for(var q:questions(r)){String key=q.get("id").toString();var g=jsonMap(grades.get(key));if(!"GRADED".equals(g.get("status")) || !seen.add(key))continue;if(decimal(g.get("score")).compareTo(decimal(q.get("score")))<0)result.put(key,Map.of("id",q.get("id"),"title",q.get("title"),"type",q.get("type"),"attemptId",r.get("id")));}}
        return new ArrayList<>(result.values());
    }
    public List<Map<String,Object>> users(String keyword) {
        Actor a=actor();teacher(a);
        if(!a.admin())return db.queryForList("select uuid uid,username from user_info where status=0 and username like ? order by username limit 50","%"+Objects.toString(keyword,"")+"%");
        return db.queryForList("select u.uuid uid,u.username,coalesce(t.role,'USER') role,coalesce(t.disabled,0) disabled,exists(select 1 from user_role ur join role r on ur.role_id=r.id where ur.uid=u.uuid and r.role='root') isRoot from user_info u left join ti_role t on t.uid=convert(u.uuid using utf8mb4) collate utf8mb4_general_ci where u.username like ? order by u.username limit 50","%"+Objects.toString(keyword,"")+"%");
    }
    @Transactional
    public void userRole(String uid, Map<String,Object> b) {
        Actor a=actor();if(!a.admin())throw new TiException(403,"需要管理员权限");if(a.uid().equals(uid))throw new TiException(400,"不能修改自己的权限");
        // Lock shared account row so concurrent role changes cannot bypass hierarchy checks.
        if(one("select uuid from user_info where uuid=? for update",uid)==null)throw new TiException(404,"用户不存在");
        boolean root=db.queryForObject("select count(*) from user_role ur join role r on ur.role_id=r.id where ur.uid=? and r.role='root'",Long.class,uid)>0;
        var old=one("select role from ti_role where uid=?",uid);String oldRole=old==null?"USER":old.get("role").toString(),role=text(b,"role",16,true);
        if(!ROLES.contains(role))throw new TiException(400,"角色无效");
        if(root || (!a.root() && (ROLES.indexOf(oldRole)>=2 || ROLES.indexOf(role)>=2)))throw new TiException(403,"不能管理同级或更高权限账号");
        db.update("insert into ti_role(uid,role,disabled,updated_by) values(?,?,?,?) on duplicate key update role=values(role),disabled=values(disabled),updated_by=values(updated_by),updated_at=now(3)",uid,role,Boolean.TRUE.equals(b.get("disabled"))?1:0,a.uid());audit(a,"USER_ROLE",uid,role);
    }
}
