package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.evaluation.EvaluationService;
import com.knowsphere.security.AuthContext;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin only (enforced in SecurityConfig). */
@RestController
@RequestMapping("/api/v1/evaluation")
public class EvaluationController {
    private final EvaluationService evaluation;
    private final AuthContext context;

    public EvaluationController(EvaluationService evaluation, AuthContext context) {
        this.evaluation = evaluation;
        this.context = context;
    }

    @PostMapping("/run")
    public EvaluationService.Report run(@Valid @RequestBody EvalRequestDto r) {
        List<EvaluationService.Question> qs = r.questions().stream()
                .map(q -> new EvaluationService.Question(q.question(), q.expectedDocument(), q.expectedKeywords(), q.answerable())).toList();
        return evaluation.run(context.userId(), new EvaluationService.Request(r.spaceId(), r.k(), r.generateAnswers(), qs));
    }

    @GetMapping("/runs")
    public List<EvaluationService.RunSummary> runs() { return evaluation.history(); }
}
