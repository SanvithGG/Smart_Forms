package com.smartforms.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartforms.backend.dto.FormDtos.CreateFormRequest;
import com.smartforms.backend.dto.FormDtos.UpdateFormRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FormUpdateTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FormService formService;

    @Autowired
    private QuestionService questionService;

    @Test
    void testUpdateFormWithValidFieldsAndCaseInsensitiveStatusSucceeds() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Original Form", "Original desc"));
        Question q1 = createQuestion(form.getId(), "First Question");

        UpdateFormRequest req = new UpdateFormRequest(
                "  Updated Form Title  ", "Updated desc", "published", q1.getId()
        );

        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Form Title"))
                .andExpect(jsonPath("$.description").value("Updated desc"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.startNodeId").value(q1.getId()));
    }

    @Test
    void testUpdateFormWithBlankStartNodeIdClearsStartNode() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Clear Start Node Form", "desc"));
        Question q1 = createQuestion(form.getId(), "Question 1");
        formService.update(form.getId(), new UpdateFormRequest(null, null, null, q1.getId()));

        UpdateFormRequest clearReq = new UpdateFormRequest(null, null, null, "   ");

        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clearReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startNodeId").value(nullValue()));
    }

    @Test
    void testUpdateFormRejectsBlankTitleWithBadRequest() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Valid Title", "desc"));

        UpdateFormRequest req = new UpdateFormRequest("   ", null, null, null);

        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Form title cannot be blank"));
    }

    @Test
    void testUpdateFormRejectsUnsupportedOrBlankStatusWithBadRequest() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Status Test Form", "desc"));

        UpdateFormRequest invalidStatus = new UpdateFormRequest(null, null, "live", null);
        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidStatus)))
                .andExpect(status().isBadRequest());

        UpdateFormRequest blankStatus = new UpdateFormRequest(null, null, "   ", null);
        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankStatus)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testUpdateFormRejectsUnknownStartNodeWithNotFound() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Unknown Start Node Form", "desc"));

        UpdateFormRequest req = new UpdateFormRequest(null, null, null, "non-existent-question-id");

        mockMvc.perform(put("/api/forms/" + form.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Start question not found"));
    }

    @Test
    void testUpdateFormRejectsStartNodeFromDifferentFormWithBadRequest() throws Exception {
        Form formA = formService.create(new CreateFormRequest(null, "Form A", "desc"));
        Form formB = formService.create(new CreateFormRequest(null, "Form B", "desc"));
        Question qB = createQuestion(formB.getId(), "Form B Question");

        UpdateFormRequest req = new UpdateFormRequest(null, null, null, qB.getId());

        mockMvc.perform(put("/api/forms/" + formA.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Start question does not belong to this form"));
    }

    private Question createQuestion(String formId, String title) {
        return questionService.create(new CreateQuestionRequest(
                formId, "MCQ", title, null, true,
                "[{\"id\":\"1\",\"label\":\"Yes\"},{\"id\":\"2\",\"label\":\"No\"}]",
                100.0, 100.0, 0
        ));
    }
}
