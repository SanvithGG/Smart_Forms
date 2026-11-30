package com.smartforms.backend.service;

import com.smartforms.backend.dto.BranchDtos;
import com.smartforms.backend.dto.FormDtos.*;
import com.smartforms.backend.dto.QuestionDtos;
import com.smartforms.backend.entity.Branch;
import com.smartforms.backend.entity.Form;
import com.smartforms.backend.entity.Question;
import com.smartforms.backend.entity.Workspace;
import com.smartforms.backend.exception.ApiException;
import com.smartforms.backend.repository.AnswerRepository;
import com.smartforms.backend.repository.BranchRepository;
import com.smartforms.backend.repository.FormRepository;
import com.smartforms.backend.repository.FormResponseRepository;
import com.smartforms.backend.repository.QuestionRepository;
import com.smartforms.backend.repository.WorkspaceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class FormService {

    private final FormRepository formRepository;
    private final QuestionRepository questionRepository;
    private final BranchRepository branchRepository;
    private final WorkspaceRepository workspaceRepository;
    private final FormResponseRepository formResponseRepository;
    private final AnswerRepository answerRepository;

    public FormService(FormRepository formRepository,
                       QuestionRepository questionRepository,
                       BranchRepository branchRepository,
                       WorkspaceRepository workspaceRepository,
                       FormResponseRepository formResponseRepository,
                       AnswerRepository answerRepository) {
        this.formRepository = formRepository;
        this.questionRepository = questionRepository;
        this.branchRepository = branchRepository;
        this.workspaceRepository = workspaceRepository;
        this.formResponseRepository = formResponseRepository;
        this.answerRepository = answerRepository;
    }

    public Form create(CreateFormRequest req) {
        String wsId = req.workspaceId();
        if (wsId == null || !workspaceRepository.existsById(wsId)) {
            wsId = workspaceRepository.findAll().stream()
                    .map(Workspace::getId)
                    .findFirst()
                    .orElse(wsId);
        }
        Form form = new Form();
        form.setWorkspaceId(wsId);
        form.setTitle(req.title());
        form.setDescription(req.description());
        return formRepository.save(Objects.requireNonNull(form));
    }

    public Form get(String id) {
        return formRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Form not found"));
    }

    public List<Form> listForWorkspace(String workspaceId) {
        return formRepository.findByWorkspaceId(workspaceId);
    }

    /**
     * Updates form metadata, status, and starting question after validating inputs and question ownership.
     */
    @Transactional
    public Form update(String id, UpdateFormRequest req) {
        Form form = get(id);
        if (req.title() != null) {
            String trimmedTitle = req.title().trim();
            if (trimmedTitle.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Form title cannot be blank");
            }
            form.setTitle(trimmedTitle);
        }
        if (req.description() != null) {
            form.setDescription(req.description());
        }
        if (req.status() != null) {
            form.setStatus(parseFormStatus(req.status()));
        }
        if (req.startNodeId() != null) {
            form.setStartNodeId(resolveValidatedStartNodeId(form.getId(), req.startNodeId()));
        }
        return formRepository.save(Objects.requireNonNull(form));
    }

    private Form.Status parseFormStatus(String rawStatus) {
        if (rawStatus.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Form status cannot be blank");
        }
        try {
            return Form.Status.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported form status: " + rawStatus);
        }
    }

    private String resolveValidatedStartNodeId(String formId, String rawStartNodeId) {
        if (rawStartNodeId.isBlank()) {
            return null;
        }
        Question startQuestion = questionRepository.findById(rawStartNodeId.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Start question not found"));
        if (!formId.equals(startQuestion.getFormId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Start question does not belong to this form");
        }
        return startQuestion.getId();
    }

    @Transactional
    public void delete(String id) {
        Objects.requireNonNull(id, "Form ID cannot be null");
        Form form = formRepository.findById(id).orElse(null);
        if (form != null && form.getStartNodeId() != null) {
            form.setStartNodeId(null);
            formRepository.saveAndFlush(form);
        }

        answerRepository.deleteByFormId(id);
        formResponseRepository.deleteByFormId(id);
        branchRepository.deleteByFormId(id);
        questionRepository.deleteByFormId(id);
        if (form != null) {
            formRepository.delete(form);
        } else {
            formRepository.deleteById(id);
        }
    }

    @Transactional(readOnly = true)
    public FormWithGraphDto getWithGraph(String id) {
        Form form = get(id);
        List<Question> questions = questionRepository.findByFormIdOrderByOrderIndexAsc(id);
        List<Branch> branches = branchRepository.findByFormId(id);

        List<QuestionDtos.QuestionResponseDto> questionDtos = questions.stream()
                .sorted(Comparator.comparing(q -> Objects.requireNonNullElse(q.getOrderIndex(), 0)))
                .map(this::toQuestionDto)
                .toList();

        List<BranchDtos.BranchResponseDto> branchDtos = branches.stream()
                .map(this::toBranchDto)
                .toList();

        return new FormWithGraphDto(toFormDto(form), questionDtos, branchDtos);
    }

    public FormResponseDto toFormDto(Form form) {
        return new FormResponseDto(
                form.getId(), form.getWorkspaceId(), form.getTitle(), form.getDescription(),
                form.getStatus().name(), form.getStartNodeId()
        );
    }

    private QuestionDtos.QuestionResponseDto toQuestionDto(Question q) {
        return new QuestionDtos.QuestionResponseDto(
                q.getId(), q.getFormId(), q.getType().name(), q.getTitle(), q.getDescription(),
                q.isRequired(), q.getOptionsJson(), q.getPositionX(), q.getPositionY(), q.getOrderIndex()
        );
    }

    private BranchDtos.BranchResponseDto toBranchDto(Branch b) {
        return new BranchDtos.BranchResponseDto(
                b.getId(), b.getFormId(), b.getSourceQuestionId(), b.getTargetQuestionId(),
                b.getConditionJson(), b.getPriority()
        );
    }
}
