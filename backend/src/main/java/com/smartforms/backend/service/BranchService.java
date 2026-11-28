package com.smartforms.backend.service;

import com.smartforms.backend.dto.BranchDtos.*;
import com.smartforms.backend.entity.Branch;
import com.smartforms.backend.entity.Question;
import com.smartforms.backend.exception.ApiException;
import com.smartforms.backend.repository.BranchRepository;
import com.smartforms.backend.repository.FormRepository;
import com.smartforms.backend.repository.QuestionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class BranchService {

    private final BranchRepository branchRepository;
    private final FormRepository formRepository;
    private final QuestionRepository questionRepository;

    public BranchService(BranchRepository branchRepository,
                         FormRepository formRepository,
                         QuestionRepository questionRepository) {
        this.branchRepository = branchRepository;
        this.formRepository = formRepository;
        this.questionRepository = questionRepository;
    }

    /**
     * Creates a branching edge after verifying the form, source question, and optional target question
     * all exist, belong to the same form, and do not form a self-loop.
     */
    @Transactional
    public Branch create(CreateBranchRequest req) {
        String formId = Objects.requireNonNull(req.formId(), "Form ID cannot be null");
        String sourceId = Objects.requireNonNull(req.sourceQuestionId(), "Source question ID cannot be null");

        if (!formRepository.existsById(formId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Form not found");
        }

        requireQuestionInForm(sourceId, formId, "Source question");

        String targetId = (req.targetQuestionId() == null || req.targetQuestionId().isBlank())
                ? null
                : req.targetQuestionId();

        if (targetId != null) {
            requireQuestionInForm(targetId, formId, "Target question");
            if (sourceId.equals(targetId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Branch source and target question cannot be the same");
            }
        }

        Branch b = new Branch();
        b.setFormId(formId);
        b.setSourceQuestionId(sourceId);
        b.setTargetQuestionId(targetId);
        b.setConditionJson(req.conditionJson());
        b.setPriority(Objects.requireNonNullElse(req.priority(), 0));
        return branchRepository.save(b);
    }

    private Question requireQuestionInForm(String questionId, String formId, String roleLabel) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, roleLabel + " not found"));
        if (!formId.equals(question.getFormId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, roleLabel + " does not belong to this form");
        }
        return question;
    }

    public List<Branch> listForForm(String formId) {
        return branchRepository.findByFormId(formId);
    }

    public Branch get(String id) {
        return branchRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Branch not found"));
    }

    public void delete(String id) {
        branchRepository.deleteById(Objects.requireNonNull(id));
    }
}
