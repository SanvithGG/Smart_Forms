package com.smartforms.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartforms.backend.dto.BranchDtos.CreateBranchRequest;
import com.smartforms.backend.dto.FormDtos.CreateFormRequest;
import com.smartforms.backend.dto.QuestionDtos.CreateQuestionRequest;
import com.smartforms.backend.entity.Form;
import com.smartforms.backend.entity.Question;
import com.smartforms.backend.service.FormService;
import com.smartforms.backend.service.QuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BranchTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FormService formService;

    @Autowired
    private QuestionService questionService;

    @Test
    void testCreateBranchBetweenSameFormQuestionsSucceeds() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Branch Test Form", "Testing valid branch"));
        Question q1 = createQuestion(form.getId(), "Question 1", 0);
        Question q2 = createQuestion(form.getId(), "Question 2", 1);

        CreateBranchRequest req = new CreateBranchRequest(
                form.getId(), q1.getId(), q2.getId(), "{\"operator\":\"equals\",\"optionId\":\"1\"}", 0
        );

        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formId").value(form.getId()))
                .andExpect(jsonPath("$.sourceQuestionId").value(q1.getId()))
                .andExpect(jsonPath("$.targetQuestionId").value(q2.getId()));
    }

    @Test
    void testCreateBranchWithBlankTargetNormalizesToNull() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Terminal Branch Form", "Testing blank target"));
        Question q1 = createQuestion(form.getId(), "Question 1", 0);

        CreateBranchRequest req = new CreateBranchRequest(
                form.getId(), q1.getId(), "   ", null, 0
        );

        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceQuestionId").value(q1.getId()))
                .andExpect(jsonPath("$.targetQuestionId").value(nullValue()));
    }

    @Test
    void testCreateBranchRejectsUnknownFormWithNotFound() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Valid Form", "desc"));
        Question q1 = createQuestion(form.getId(), "Question 1", 0);

        CreateBranchRequest req = new CreateBranchRequest(
                "non-existent-form", q1.getId(), null, null, 0
        );

        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound());
    }

    @Test
    void testCreateBranchRejectsUnknownSourceOrTargetWithNotFound() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Missing Question Form", "desc"));
        Question q1 = createQuestion(form.getId(), "Question 1", 0);

        CreateBranchRequest badSource = new CreateBranchRequest(
                form.getId(), "missing-source-id", q1.getId(), null, 0
        );
        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badSource)))
                .andExpect(status().isNotFound());

        CreateBranchRequest badTarget = new CreateBranchRequest(
                form.getId(), q1.getId(), "missing-target-id", null, 0
        );
        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badTarget)))
                .andExpect(status().isNotFound());
    }

    @Test
    void testCreateBranchRejectsCrossFormQuestionsWithBadRequest() throws Exception {
        Form formA = formService.create(new CreateFormRequest(null, "Form A", "desc"));
        Question qA = createQuestion(formA.getId(), "Form A Q1", 0);

        Form formB = formService.create(new CreateFormRequest(null, "Form B", "desc"));
        Question qB = createQuestion(formB.getId(), "Form B Q1", 0);

        CreateBranchRequest crossSource = new CreateBranchRequest(
                formA.getId(), qB.getId(), qA.getId(), null, 0
        );
        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossSource)))
                .andExpect(status().isBadRequest());

        CreateBranchRequest crossTarget = new CreateBranchRequest(
                formA.getId(), qA.getId(), qB.getId(), null, 0
        );
        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossTarget)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testCreateBranchRejectsSelfLoopWithBadRequest() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Self Loop Form", "desc"));
        Question q1 = createQuestion(form.getId(), "Question 1", 0);

        CreateBranchRequest selfLoop = new CreateBranchRequest(
                form.getId(), q1.getId(), q1.getId(), null, 0
        );
        mockMvc.perform(post("/api/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selfLoop)))
                .andExpect(status().isBadRequest());
    }

    private Question createQuestion(String formId, String title, int orderIndex) {
        return questionService.create(new CreateQuestionRequest(
                formId, "MCQ", title, null, true,
                "[{\"id\":\"1\",\"label\":\"Yes\"},{\"id\":\"2\",\"label\":\"No\"}]",
                100.0, 100.0, orderIndex
        ));
    }
}
