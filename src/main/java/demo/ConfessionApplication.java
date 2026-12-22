package demo;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @RestController @RequestMapping("/api")
public class ConfessionApplication {
 private static final Map<String,List<String>> FIELDS=Map.of(
  "confessions",List.of("author","recipient","content","anonymous"),
  "activity_categories",List.of("name","description"),
  "social_activities",List.of("category_id","title","location","activity_on","capacity","organizer","description","status"),
  "friend_requests",List.of("from_user","to_user","message"),
  "campus_news",List.of("title","category","content","author","published_on"),
  "forum_posts",List.of("author","title","content"),
  "comments",List.of("target_kind","target_id","author","content"),
  "favorites",List.of("target_kind","target_id","user_name")
 );
 private final JdbcTemplate db;
 public ConfessionApplication(JdbcTemplate db){this.db=db;}
 public static void main(String[] args){SpringApplication.run(ConfessionApplication.class,args);}
 @GetMapping("/my_confessions") List<Map<String,Object>> mine(@RequestParam(defaultValue="我") String author){return db.queryForList("SELECT * FROM confessions WHERE author=? ORDER BY id DESC",author);}
 @GetMapping("/{module}") List<Map<String,Object>> list(@PathVariable String module){fields(module);return db.queryForList("SELECT * FROM "+module+" ORDER BY id DESC");}
 @PostMapping("/{module}") @ResponseStatus(HttpStatus.CREATED) void create(@PathVariable String module,@RequestBody Map<String,Object> input){insert(module,input);}
 private void insert(String module,Map<String,Object> input){List<String> cols=fields(module);List<Object> vals=new ArrayList<>();for(String c:cols)vals.add(validate(c,input.get(c)));verifyTarget(module,input);if(module.equals("social_activities")&&!"open".equals(input.get("status"))&& !"closed".equals(input.get("status")))throw error(HttpStatus.BAD_REQUEST,"活动状态无效");String marks=String.join(",",Collections.nCopies(cols.size(),"?"));db.update("INSERT INTO "+module+" ("+String.join(",",cols)+") VALUES ("+marks+")",vals.toArray());}
 @PutMapping("/{module}/{id}") void edit(@PathVariable String module,@PathVariable long id,@RequestBody Map<String,Object> input){List<String> cols=fields(module);List<Object> vals=new ArrayList<>();for(String c:cols)vals.add(validate(c,input.get(c)));verifyTarget(module,input);vals.add(id);String set=String.join(",",cols.stream().map(c->c+"=?").toList());if(db.update("UPDATE "+module+" SET "+set+" WHERE id=?",vals.toArray())==0)throw error(HttpStatus.NOT_FOUND,"记录不存在");}
 @DeleteMapping("/{module}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@PathVariable String module,@PathVariable long id){fields(module);if(db.update("DELETE FROM "+module+" WHERE id=?",id)==0)throw error(HttpStatus.NOT_FOUND,"记录不存在");}
 @PostMapping("/friend_requests/{id}/accept") void accept(@PathVariable long id){if(db.update("UPDATE friend_requests SET status='accepted' WHERE id=? AND status='pending'",id)==0)throw error(HttpStatus.CONFLICT,"好友申请不存在或已处理");}
 @PostMapping("/friend_requests/{id}/decline") void decline(@PathVariable long id){if(db.update("UPDATE friend_requests SET status='declined' WHERE id=? AND status='pending'",id)==0)throw error(HttpStatus.CONFLICT,"好友申请不存在或已处理");}
 private void verifyTarget(String module,Map<String,Object> input){if(List.of("comments","favorites").contains(module)){Object kind=input.get("target_kind");String table="confession".equals(kind)?"confessions":"forum".equals(kind)?"forum_posts":null;if(table==null)throw error(HttpStatus.BAD_REQUEST,"目标类型无效");long id=identifier(input.get("target_id"));if(db.queryForList("SELECT id FROM "+table+" WHERE id=?",id).isEmpty())throw error(HttpStatus.BAD_REQUEST,"目标内容不存在");}}
 private List<String> fields(String m){List<String> f=FIELDS.get(m);if(f==null)throw error(HttpStatus.NOT_FOUND,"模块不存在");return f;}
 private Object validate(String c,Object v){if(c.endsWith("_on")){try{return LocalDate.parse(String.valueOf(v));}catch(DateTimeParseException e){throw error(HttpStatus.BAD_REQUEST,"日期格式无效");}}if(c.endsWith("_id"))return identifier(v);if(c.equals("capacity")){try{int n=Integer.parseInt(String.valueOf(v));if(n>0&&n<=1000)return n;}catch(NumberFormatException ignored){}throw error(HttpStatus.BAD_REQUEST,"人数须为有效正整数");}if(c.equals("anonymous")){if(v instanceof Boolean b)return b;throw error(HttpStatus.BAD_REQUEST,"匿名选项无效");}int max=switch(c){case "description","message"->800;case "content"->2000;case "title"->150;case "location"->150;default->100;};if(v instanceof String s&&!s.isBlank()&&s.strip().length()<=max)return s.strip();throw error(HttpStatus.BAD_REQUEST,"必填文本为空或长度超限");}
 private long identifier(Object v){try{long id=Long.parseLong(String.valueOf(v));if(id>0)return id;}catch(NumberFormatException ignored){}throw error(HttpStatus.BAD_REQUEST,"请选择有效关联记录");}
 private ResponseStatusException error(HttpStatus s,String m){return new ResponseStatusException(s,m);}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<Map<String,String>> problem(ResponseStatusException e){return ResponseEntity.status(e.getStatus()).body(Map.of("error",e.getReason()));}
 @ExceptionHandler(DataIntegrityViolationException.class) @ResponseStatus(HttpStatus.CONFLICT) Map<String,String> conflict(){return Map.of("error","记录重复、关联内容不存在或数据库约束不满足");}
}
