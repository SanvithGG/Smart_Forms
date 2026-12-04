package com.smartforms.backend;

import com.smartforms.backend.dto.FormDtos.CreateFormRequest;
import com.smartforms.backend.dto.FormDtos.UpdateFormRequest;
import com.smartforms.backend.dto.QuestionDtos.CreateQuestionRequest;
import com.smartforms.backend.dto.SubmissionDtos.ResponseSummaryDto;
import com.smartforms.backend.dto.SubmissionDtos.StartResponseRequest;
import com.smartforms.backend.dto.SubmissionDtos.SubmitAnswerRequest;
import com.smartforms.backend.entity.Form;
import com.smartforms.backend.entity.Question;
import com.smartforms.backend.exception.ApiException;
import com.smartforms.backend.service.FormService;
import com.smartforms.backend.service.QuestionService;
import com.smartforms.backend.service.SubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SubmissionTests {

    @Autowired
    private FormService formService;

    @Autowired
    private QuestionService questionService;

    @Autowired
    private SubmissionService submissionService;

    @Autowired
    private com.smartforms.backend.service.BranchService branchService;

    @Autowired
    private com.smartforms.backend.service.BranchConditionEvaluator branchConditionEvaluator;

    @Test
    void testSubmitAndGetSummaryWithNullValueSucceeds() {
        Form form = formService.create(new CreateFormRequest(null, "Optional Answer Form", "Testing null answer values"));

        Question question = questionService.create(new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "Optional Feedback", null, false,
                null, 100.0, 100.0, 0
        ));

        formService.update(form.getId(), new UpdateFormRequest(
                null, null, "PUBLISHED", question.getId()
        ));

        var startResult = submissionService.start(form.getId(), new StartResponseRequest("anon-user-1"));

        // Submitting null value should succeed without error
        assertDoesNotThrow(() -> submissionService.submitAnswer(
                startResult.responseId(), new SubmitAnswerRequest(question.getId(), null)
        ));

        // getSummary and listSummariesForForm should not throw NullPointerException on null value
        ResponseSummaryDto summary = assertDoesNotThrow(() -> submissionService.getSummary(startResult.responseId()));
        assertNotNull(summary);
        assertEquals(1, summary.answers().size());
        assertEquals(question.getId(), summary.answers().get(0).get("questionId"));
        assertNull(summary.answers().get(0).get("value"));

        List<ResponseSummaryDto> allSummaries = assertDoesNotThrow(() -> submissionService.listSummariesForForm(form.getId()));
        assertFalse(allSummaries.isEmpty());
    }

    @Test
    void testReSubmitAnswerUpdatesExistingAnswerWithoutDuplicates() {
        Form form = formService.create(new CreateFormRequest(null, "Re-submit Answer Form", "Testing answer updating"));

        Question q1 = questionService.create(new CreateQuestionRequest(
                form.getId(), "MCQ", "Choose favorite framework", null, true,
                "[{\"id\":\"1\",\"label\":\"React\"},{\"id\":\"2\",\"label\":\"Vue\"}]",
                100.0, 100.0, 0
        ));

        Question q2 = questionService.create(new CreateQuestionRequest(
                form.getId(), "MCQ", "Next question", null, true,
                "[{\"id\":\"1\",\"label\":\"Yes\"}]",
                200.0, 100.0, 1
        ));

        // Create fallback branch from q1 to q2 so session stays in progress
        branchService.create(new com.smartforms.backend.dto.BranchDtos.CreateBranchRequest(
                form.getId(), q1.getId(), q2.getId(), null, 0
        ));

        formService.update(form.getId(), new UpdateFormRequest(
                null, null, "PUBLISHED", q1.getId()
        ));

        var startResult = submissionService.start(form.getId(), new StartResponseRequest("anon-user-2"));

        // Initial submission for q1
        var nextStep1 = submissionService.submitAnswer(startResult.responseId(), new SubmitAnswerRequest(q1.getId(), "1"));
        assertFalse(nextStep1.completed());
        assertEquals(q2.getId(), nextStep1.nextQuestionId());

        ResponseSummaryDto summary1 = submissionService.getSummary(startResult.responseId());
        assertEquals(1, summary1.answers().size());
        assertEquals("1", summary1.answers().get(0).get("value"));

        // Re-submitting for the same question q1 while session is in progress should update the answer, not duplicate it
        var nextStep2 = submissionService.submitAnswer(startResult.responseId(), new SubmitAnswerRequest(q1.getId(), "2"));
        assertFalse(nextStep2.completed());

        ResponseSummaryDto summary2 = submissionService.getSummary(startResult.responseId());
        assertEquals(1, summary2.answers().size(), "There should only be 1 answer for this question");
        assertEquals("2", summary2.answers().get(0).get("value"), "The answer value should be updated to '2'");
    }

    @Test
    void testSubmitAnswerRejectsUnknownQuestionIdWithNotFound() {
        Form form = formService.create(new CreateFormRequest(null, "Unknown Question Form", "Testing unknown question"));
        Question q1 = questionService.create(new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "Valid Question", null, true,
                null, 100.0, 100.0, 0
        ));
        formService.update(form.getId(), new UpdateFormRequest(
                null, null, "PUBLISHED", q1.getId()
        ));

        var startResult = submissionService.start(form.getId(), new StartResponseRequest("anon-user-3"));

        ApiException ex = assertThrows(ApiException.class, () -> submissionService.submitAnswer(
                startResult.responseId(), new SubmitAnswerRequest("non-existent-question-id", "hello")
        ));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());

        ResponseSummaryDto summary = submissionService.getSummary(startResult.responseId());
        assertTrue(summary.answers().isEmpty());
        assertEquals("IN_PROGRESS", summary.status());
    }

    @Test
    void testSubmitAnswerRejectsQuestionFromDifferentFormWithBadRequest() {
        Form formA = formService.create(new CreateFormRequest(null, "Form A", "First form"));
        Question qA = questionService.create(new CreateQuestionRequest(
                formA.getId(), "SHORT_TEXT", "Form A Question", null, true,
                null, 100.0, 100.0, 0
        ));
        formService.update(formA.getId(), new UpdateFormRequest(
                null, null, "PUBLISHED", qA.getId()
        ));

        Form formB = formService.create(new CreateFormRequest(null, "Form B", "Second form"));
        Question qB = questionService.create(new CreateQuestionRequest(
                formB.getId(), "SHORT_TEXT", "Form B Question", null, true,
                null, 100.0, 100.0, 0
        ));
        formService.update(formB.getId(), new UpdateFormRequest(
                null, null, "PUBLISHED", qB.getId()
        ));

        var startResultA = submissionService.start(formA.getId(), new StartResponseRequest("anon-user-4"));

        ApiException ex = assertThrows(ApiException.class, () -> submissionService.submitAnswer(
                startResultA.responseId(), new SubmitAnswerRequest(qB.getId(), "cross-form-answer")
        ));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());

        ResponseSummaryDto summary = submissionService.getSummary(startResultA.responseId());
        assertTrue(summary.answers().isEmpty());
        assertEquals("IN_PROGRESS", summary.status());
    }

    @Test
    void testEmptyJsonObjectConditionActsAsFallbackBranchAfterConditionalBranches() {
        assertTrue(branchConditionEvaluator.isDefaultCondition(null));
        assertTrue(branchConditionEvaluator.isDefaultCondition("   "));
        assertTrue(branchConditionEvaluator.isDefaultCondition("{}"));
        assertTrue(branchConditionEvaluator.isDefaultCondition("  {  }  "));
        assertTrue(branchConditionEvaluator.matches("{}", "any-answer"));
        assertFalse(branchConditionEvaluator.isDefaultCondition("{\"operator\":\"equals\",\"optionId\":\"1\"}"));
        assertFalse(branchConditionEvaluator.isDefaultCondition("{invalid-json"));

        Form form = formService.create(new CreateFormRequest(null, "Empty Json Fallback Form", "Testing {} fallback"));
        Question q1 = questionService.create(new CreateQuestionRequest(
                form.getId(), "MCQ", "Choose path", null, true,
                "[{\"id\":\"1\",\"label\":\"Conditional\"},{\"id\":\"2\",\"label\":\"Fallback\"}]",
                100.0, 100.0, 0
        ));
        Question qConditional = questionService.create(new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "Conditional Target", null, false,
                null, 200.0, 100.0, 1
        ));
        Question qFallback = questionService.create(new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "Fallback Target", null, false,
                null, 200.0, 200.0, 2
        ));

        // Even with lower priority number (0), {} must behave as a fallback after conditional branch (priority 1)
        branchService.create(new com.smartforms.backend.dto.BranchDtos.CreateBranchRequest(
                form.getId(), q1.getId(), qFallback.getId(), "{}", 0
        ));
        branchService.create(new com.smartforms.backend.dto.BranchDtos.CreateBranchRequest(
                form.getId(), q1.getId(), qConditional.getId(), "{\"operator\":\"equals\",\"optionId\":\"1\"}", 1
        ));

        formService.update(form.getId(), new UpdateFormRequest(null, null, "PUBLISHED", q1.getId()));

        var conditionalSession = submissionService.start(form.getId(), new StartResponseRequest("cond-user"));
        var condNext = submissionService.submitAnswer(
                conditionalSession.responseId(), new SubmitAnswerRequest(q1.getId(), "1")
        );
        assertFalse(condNext.completed());
        assertEquals(qConditional.getId(), condNext.nextQuestionId());

        var fallbackSession = submissionService.start(form.getId(), new StartResponseRequest("fallback-user"));
        var fallbackNext = submissionService.submitAnswer(
                fallbackSession.responseId(), new SubmitAnswerRequest(q1.getId(), "2")
        );
        assertFalse(fallbackNext.completed());
        assertEquals(qFallback.getId(), fallbackNext.nextQuestionId());
    }
}
