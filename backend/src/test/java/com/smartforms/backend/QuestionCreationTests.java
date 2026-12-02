package com.smartforms.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartforms.backend.dto.FormDtos.CreateFormRequest;
import com.smartforms.backend.dto.QuestionDtos.CreateQuestionRequest;
import com.smartforms.backend.dto.QuestionDtos.UpdateQuestionRequest;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuestionCreationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FormService formService;

    @Autowired
    private QuestionService questionService;

    @Test
    void testCreateQuestionForExistingFormSucceeds() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Question Test Form", "Testing valid question creation"));

        CreateQuestionRequest req = new CreateQuestionRequest(
                form.getId(), "mcq", "Favorite Framework?", null, true,
                "[{\"id\":\"1\",\"label\":\"React\"},{\"id\":\"2\",\"label\":\"Vue\"}]",
                100.0, 100.0, 0
        );

        mockMvc.perform(post("/api/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.formId").value(form.getId()))
                .andExpect(jsonPath("$.type").value("MCQ"));
    }

    @Test
    void testCreateQuestionRejectsUnknownFormWithNotFound() throws Exception {
        CreateQuestionRequest req = new CreateQuestionRequest(
                "non-existent-form-id", "MCQ", "Orphan Question", null, true,
                "[{\"id\":\"1\",\"label\":\"Yes\"}]",
                0.0, 0.0, 0
        );

        mockMvc.perform(post("/api/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Form not found"));
    }

    @Test
    void testCreateQuestionRejectsUnsupportedOrBlankTypeWithBadRequest() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Invalid Type Form", "desc"));

        CreateQuestionRequest invalidType = new CreateQuestionRequest(
                form.getId(), "SINGLE_CHOICE", "Invalid Type Question", null, true,
                null, 0.0, 0.0, 0
        );
        mockMvc.perform(post("/api/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidType)))
                .andExpect(status().isBadRequest());

        CreateQuestionRequest blankType = new CreateQuestionRequest(
                form.getId(), "   ", "Blank Type Question", null, true,
                null, 0.0, 0.0, 0
        );
        mockMvc.perform(post("/api/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankType)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testUpdateQuestionRejectsUnsupportedTypeWithBadRequest() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Update Type Form", "desc"));
        Question question = questionService.create(new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "Initial Question", null, false,
                null, 0.0, 0.0, 0
        ));

        UpdateQuestionRequest invalidUpdate = new UpdateQuestionRequest(
                "UNKNOWN_TYPE", null, null, null, null, null, null, null
        );

        mockMvc.perform(put("/api/questions/" + question.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidUpdate)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testCreateAndUpdateQuestionTrimTitleAndRejectBlankTitleOnUpdate() throws Exception {
        Form form = formService.create(new CreateFormRequest(null, "Question Title Validation Form", "desc"));

        CreateQuestionRequest createReq = new CreateQuestionRequest(
                form.getId(), "SHORT_TEXT", "  Initial Trimmed Title  ", null, false,
                null, 0.0, 0.0, 0
        );

        Question created = questionService.create(createReq);
        org.junit.jupiter.api.Assertions.assertEquals("Initial Trimmed Title", created.getTitle());

        UpdateQuestionRequest blankUpdate = new UpdateQuestionRequest(
                null, "   ", null, null, null, null, null, null
        );
        mockMvc.perform(put("/api/questions/" + created.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankUpdate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Question title cannot be blank"));

        UpdateQuestionRequest validUpdate = new UpdateQuestionRequest(
                null, "  Updated Trimmed Title  ", null, null, null, null, null, null
        );
        mockMvc.perform(put("/api/questions/" + created.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Trimmed Title"));
    }
}
