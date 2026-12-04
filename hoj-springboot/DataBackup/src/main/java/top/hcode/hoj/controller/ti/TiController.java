package top.hcode.hoj.controller.ti;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.annotation.AnonApi;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.manager.ti.*;
import java.util.*;

@RestController
@RequestMapping("/api/ti")
@RequiredArgsConstructor
public class TiController {
    private final TiService service;
    @ExceptionHandler(TiException.class)
    public CommonResult<Void> error(TiException e) { return CommonResult.errorResponse(e.getMessage(),e.status); }
    @GetMapping("/me") public CommonResult<?> me() {return CommonResult.successResponse(service.actor());}
    @GetMapping("/settings") @AnonApi public CommonResult<?> settings() {return CommonResult.successResponse(service.settings());}
    @PutMapping("/settings") public CommonResult<?> settings(@RequestBody Map<String,Object> b) {service.settings(b);return CommonResult.successResponse();}
    @GetMapping("/questions") public CommonResult<?> questions(@RequestParam(defaultValue="") String keyword,@RequestParam(defaultValue="") String type,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="false") boolean manage) {return CommonResult.successResponse(service.listQuestions(keyword,type,page,manage));}
    @GetMapping("/questions/{id}") public CommonResult<?> question(@PathVariable long id,@RequestParam(defaultValue="false") boolean manage){return CommonResult.successResponse(service.question(id,manage));}
    @PostMapping("/questions") public CommonResult<?> createQuestion(@RequestBody Map<String,Object> b){return CommonResult.successResponse(service.saveQuestion(null,b));}
    @PutMapping("/questions/{id}") public CommonResult<?> updateQuestion(@PathVariable long id,@RequestBody Map<String,Object> b){return CommonResult.successResponse(service.saveQuestion(id,b));}
    @DeleteMapping("/questions/{id}") public CommonResult<?> deleteQuestion(@PathVariable long id){service.deleteQuestion(id);return CommonResult.successResponse();}
    @GetMapping("/sets") public CommonResult<?> sets(@RequestParam(defaultValue="false") boolean manage){return CommonResult.successResponse(service.sets(manage));}
    @GetMapping("/sets/{id}") public CommonResult<?> set(@PathVariable long id,@RequestParam(defaultValue="false") boolean manage){return CommonResult.successResponse(service.set(id,manage));}
    @PostMapping("/sets") public CommonResult<?> createSet(@RequestBody Map<String,Object> b){return CommonResult.successResponse(service.saveSet(null,b));}
    @PutMapping("/sets/{id}") public CommonResult<?> updateSet(@PathVariable long id,@RequestBody Map<String,Object> b){return CommonResult.successResponse(service.saveSet(id,b));}
    @DeleteMapping("/sets/{id}") public CommonResult<?> deleteSet(@PathVariable long id){service.deleteSet(id);return CommonResult.successResponse();}
    @PostMapping("/attempts") public CommonResult<?> start(@RequestBody Map<String,Object> b){return CommonResult.successResponse(service.start(b));}
    @GetMapping("/attempts") public CommonResult<?> attempts(@RequestParam(defaultValue="false") boolean review){return CommonResult.successResponse(service.attempts(review));}
    @GetMapping("/attempts/{id}") public CommonResult<?> attempt(@PathVariable long id){return CommonResult.successResponse(service.attempt(id));}
    @PutMapping("/attempts/{id}/answers") public CommonResult<?> save(@PathVariable long id,@RequestBody Map<String,Object> b){service.saveAnswers(id,b,false);return CommonResult.successResponse();}
    @PostMapping("/attempts/{id}/submit") public CommonResult<?> submit(@PathVariable long id,@RequestBody Map<String,Object> b){service.saveAnswers(id,b,true);return CommonResult.successResponse();}
    @PostMapping("/attempts/{id}/review") public CommonResult<?> review(@PathVariable long id,@RequestBody Map<String,Object> b){service.review(id,b);return CommonResult.successResponse();}
    @GetMapping("/mistakes") public CommonResult<?> mistakes(){return CommonResult.successResponse(service.mistakes());}
    @GetMapping("/users") public CommonResult<?> users(@RequestParam(defaultValue="") String keyword){return CommonResult.successResponse(service.users(keyword));}
    @PutMapping("/users/{uid}") public CommonResult<?> userRole(@PathVariable String uid,@RequestBody Map<String,Object> b){service.userRole(uid,b);return CommonResult.successResponse();}
}
